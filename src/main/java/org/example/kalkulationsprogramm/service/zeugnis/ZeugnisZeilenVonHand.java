package org.example.kalkulationsprogramm.service.zeugnis;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisStand;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ZeileEingabe;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Material, das jemand von Hand einträgt, weil es im Zeugnis nicht oder falsch gelesen wurde. Jede Änderung zählt wie
 * eine Aufteilung von Hand: Das Auslesen überschreibt danach nichts mehr. Gelesene Zeilen bleiben, wie sie sind.
 */
@Service
@RequiredArgsConstructor
public class ZeugnisZeilenVonHand {

    private final ZeugnisAufteilungRepository aufteilungen;
    private final ZeugnisTeilRepository teile;
    private final ZeugnisZeileRepository zeilen;
    private final ZeugnisDateien dateien;
    private final Clock uhr;

    /** Das gesperrte Zeugnis; {@code zeilen} hält jede Änderung mit. */
    private record Offen(ZeugnisAufteilung aufteilung, List<ZeugnisTeil> teile, List<ZeugnisZeile> zeilen,
            boolean teilHeisstWieSeinMaterial) {

        List<ZeugnisZeile> in(ZeugnisTeil teil) {
            return zeilen.stream().filter(z -> z.getTeil().equals(teil)).toList();
        }
    }

    /** @return ID der neuen Zeile */
    @Transactional
    public Long trageEin(Long teilId, ZeileEingabe eingabe, Mitarbeiter von) {
        Offen offen = sperre(teile.findeDokumentId(teilId).orElseThrow(ZeugnisAnsicht::nichtGefunden));
        ZeugnisTeil teil = offen.teile().stream().filter(t -> t.getId().equals(teilId)).findFirst()
                .orElseThrow(ZeugnisAnsicht::nichtGefunden);
        List<ZeugnisZeile> ersetzt = offen.in(teil).stream().filter(ZeugnisZeile::istErsetzbar).toList();
        offen.zeilen().removeAll(ersetzt);
        if (offen.zeilen().size() >= WerkstoffzeugnisDto.MAX_ZEILEN) {
            throw new UngueltigeEingabeException("Ein Zeugnis hat höchstens 300 Zeilen.");
        }
        zeilen.deleteAll(ersetzt);
        int nr = offen.in(teil).stream().mapToInt(ZeugnisZeile::getNr).max().orElse(0) + 1;
        ZeugnisZeile neu = zeilen.save(ZeugnisZeile.vonHand(teil, nr, merkmale(eingabe)));
        offen.zeilen().add(neu);
        schliesseAb(offen, von);
        return neu.getId();
    }

    @Transactional
    public void aendere(Long zeileId, ZeileEingabe eingabe, Mitarbeiter von) {
        Offen offen = sperreZuZeile(zeileId);
        vonHand(offen, zeileId).setMerkmale(merkmale(eingabe));
        schliesseAb(offen, von);
    }

    /** Ein Teil ohne Material behält eine Zeile mit seinem Namen, damit er sich zuordnen lässt. */
    @Transactional
    public void loesche(Long zeileId, Mitarbeiter von) {
        Offen offen = sperreZuZeile(zeileId);
        ZeugnisZeile zeile = vonHand(offen, zeileId);
        ZeugnisTeil teil = zeile.getTeil();
        offen.zeilen().remove(zeile);
        zeilen.delete(zeile);
        schliesseAb(offen, von);
        if (offen.in(teil).isEmpty()) {
            zeilen.save(ZeugnisZeile.platzhalter(teil, 1, teil.getBezeichnung()));
        }
    }

    private Offen sperreZuZeile(Long zeileId) {
        return sperre(zeilen.findeDokumentId(zeileId).orElseThrow(ZeugnisAnsicht::zeileNichtGefunden));
    }

    /** Erst sperren, dann lesen: Sonst stünden hier Zeilen von vor dem letzten Speichern. */
    private Offen sperre(Long dokumentId) {
        ZeugnisAufteilung aufteilung = aufteilungen.sperre(dokumentId).orElseThrow(ZeugnisAnsicht::nichtGefunden);
        if (aufteilung.wirdGelesen(LocalDateTime.now(uhr))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ZeugnisDateien.WIRD_GELESEN);
        }
        List<ZeugnisTeil> vorhandene = teile.findeZuDokument(dokumentId);
        List<ZeugnisZeile> alle = new ArrayList<>(zeilen.findeZuDokumenten(List.of(dokumentId)));
        return new Offen(aufteilung, vorhandene, alle, !istGeteilt(vorhandene)
                && vorhandene.getFirst().getBezeichnung().equals(ZeugnisAblage.nameFuer(alle)));
    }

    private static ZeugnisZeile vonHand(Offen offen, Long zeileId) {
        ZeugnisZeile zeile = offen.zeilen().stream().filter(z -> z.getId().equals(zeileId)).findFirst()
                .orElseThrow(ZeugnisAnsicht::zeileNichtGefunden);
        if (!zeile.isVonHand()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Diese Angaben stammen aus dem Zeugnis und lassen sich nicht ändern.");
        }
        return zeile;
    }

    private void schliesseAb(Offen offen, Mitarbeiter von) {
        if (offen.teilHeisstWieSeinMaterial()) {
            offen.teile().getFirst().setBezeichnung(ZeugnisAblage.nameFuer(offen.zeilen()));
        }
        offen.aufteilung().speichereVonHand(stand(offen), von, LocalDateTime.now(uhr));
    }

    private ZeugnisStand stand(Offen offen) {
        if (!istGeteilt(offen.teile())) {
            return ZeugnisStand.GANZ;
        }
        Integer seiten = dateien.lage(offen.aufteilung().getDokument()).seiten();
        return seiten != null && ZeugnisSeiten.offene(
                offen.teile().stream().map(t -> ZeugnisSeiten.von(t, seiten)).toList(), seiten).isEmpty()
                        ? ZeugnisStand.AUFGETEILT : ZeugnisStand.PRUEFEN;
    }

    private static boolean istGeteilt(List<ZeugnisTeil> teile) {
        return teile.size() > 1 || teile.getFirst().getSeiten() != null;
    }

    private static ZeugnisMerkmale merkmale(ZeileEingabe e) {
        return new ZeugnisMerkmale(e.bezeichnung().strip(), leerAlsNull(e.artikelnummer()), leerAlsNull(e.werkstoff()),
                leerAlsNull(e.charge()), leerAlsNull(e.abmessung()), e.menge(), leerAlsNull(e.einheit()));
    }

    private static String leerAlsNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
