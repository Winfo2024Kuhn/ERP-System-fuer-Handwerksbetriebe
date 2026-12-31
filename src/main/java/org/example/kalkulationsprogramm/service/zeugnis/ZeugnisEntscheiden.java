package org.example.kalkulationsprogramm.service.zeugnis;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.PositionsSuchtext;
import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.domain.ZeugnisZeilePosition;
import org.example.kalkulationsprogramm.domain.ZeugnisZeilePosition.Wahl;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.LieferbelegPosition;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.PositionRef;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Gewaehlt;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnungen.Auswertung;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Hält fest, zu welchen Positionen eine Zeugniszeile gehört, wenn es jemand von Hand entscheidet, und nimmt das
 * wieder zurück. Die Aufteilung bleibt dabei unverändert, sie wird nur gesperrt, damit die Zeile nicht zugleich
 * neu ausgelesen wird.
 */
@Service
@RequiredArgsConstructor
public class ZeugnisEntscheiden {

    private final ZeugnisAufteilungRepository aufteilungen;
    private final ZeugnisZeileRepository zeilen;
    private final ZeugnisZuordnungen zuordnungen;
    private final LieferantDokumentRepository dokumente;
    private final Clock uhr;

    private record ZeileImDokument(Long dokumentId, ZeugnisZeile zeile) {
    }

    private ZeileImDokument sperre(Long zeileId) {
        Long dokumentId = zeilen.findeDokumentId(zeileId).orElseThrow(ZeugnisAnsicht::zeileNichtGefunden);
        aufteilungen.sperre(dokumentId);
        return new ZeileImDokument(dokumentId, zeilen.findById(zeileId).orElseThrow(ZeugnisAnsicht::zeileNichtGefunden));
    }

    /**
     * Gewähltes auf Belegen, die der Angemeldete nicht sehen darf, bleibt: Er kann es nicht mitschicken und soll es
     * nicht unbemerkt löschen.
     *
     * @param positionIds leer = gehört zu keiner Position, soweit der Angemeldete sie sieht
     */
    @Transactional
    public void ordneZu(Long zeileId, List<Long> positionIds, Mitarbeiter von, ZeugnisSicht sicht) {
        if (positionIds.size() > WerkstoffzeugnisDto.MAX_POSITIONEN_JE_ZEILE) {
            throw new UngueltigeEingabeException("Eine Zeile kann zu höchstens 50 Positionen gehören.");
        }
        ZeileImDokument g = sperre(zeileId);
        Auswertung auswertung = auswertung(g);
        Map<Long, LieferbelegPosition> erlaubt = sichtbare(auswertung, g, sicht).stream()
                .collect(Collectors.toMap(LieferbelegPosition::id, Function.identity()));
        Stream<Wahl> neu = positionIds.stream().distinct().map(id -> wahl(auswertung, g, erlaubt.get(id)));
        Stream<Wahl> verborgen = g.zeile().getGewaehlt().stream().filter(p -> !sicht.darf(p.getDokument().getTyp()))
                .map(ZeugnisZeilePosition::alsWahl);
        g.zeile().entscheide(Stream.concat(neu, verborgen).toList(), von, LocalDateTime.now(uhr));
    }

    private Wahl wahl(Auswertung auswertung, ZeileImDokument g, LieferbelegPosition position) {
        if (position == null) {
            throw new UngueltigeEingabeException(
                    "Eine Position gehört nicht zu den Belegen dieses Zeugnisses. Bitte lade die Liste neu.");
        }
        Gewaehlt gewaehlt = auswertung.merke(g.dokumentId(), position);
        return new Wahl(dokumente.getReferenceById(position.dokumentId()), gewaehlt.rang(), gewaehlt.anzahl(),
                ZeugnisMerkmale.von(position.ware()));
    }

    @Transactional
    public void nimmZurueck(Long zeileId) {
        sperre(zeileId).zeile().nimmEntscheidungZurueck();
    }

    /**
     * Positionen zur Auswahl, passende zuerst. Sortiert wird nach dem gerechneten Vergleich, das kann die Datenbank
     * nicht; die Menge ist auf die Belege dieses einen Zeugnisses begrenzt.
     */
    @Transactional(readOnly = true)
    public Seite<PositionRef> positionen(Long zeileId, String suche, Pageable seite, ZeugnisSicht sicht) {
        Long dokumentId = zeilen.findeDokumentId(zeileId).orElseThrow(ZeugnisAnsicht::zeileNichtGefunden);
        ZeugnisZeile zeile = zeilen.findById(zeileId).orElseThrow(ZeugnisAnsicht::zeileNichtGefunden);
        List<String> woerter = PositionsSuchtext.suchwoerter(suche);
        ZeileImDokument g = new ZeileImDokument(dokumentId, zeile);
        List<PositionRef> passende = sichtbare(auswertung(g), g, sicht).stream()
                .filter(p -> enthaeltAlle(p.ware(), woerter)).map(p -> ZeugnisDtos.position(p, p.ware().menge()))
                .toList();
        return ZeugnisDtos.seite(passende, seite);
    }

    private Auswertung auswertung(ZeileImDokument g) {
        return zuordnungen.zuZeugnissen(List.of(g.dokumentId()));
    }

    private static List<LieferbelegPosition> sichtbare(Auswertung auswertung, ZeileImDokument g, ZeugnisSicht sicht) {
        return auswertung.passendeZuerst(g.dokumentId(), g.zeile()).stream()
                .filter(p -> sicht.darf(p.typ())).toList();
    }

    private static boolean enthaeltAlle(GespeichertePosition p, List<String> woerter) {
        String text = PositionsSuchtext.bilde(p.bezeichnung(), p.externeArtikelnummer(), p.werkstoff(), p.charge(),
                p.abmessung());
        return woerter.stream().allMatch(w -> text != null && text.contains(w));
    }
}
