package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Dokument;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBau;
import org.example.kalkulationsprogramm.service.wareneingang.GeltendeBestellung.Bestellung;
import org.example.kalkulationsprogramm.service.wareneingang.RechnungsRueckstellung.Ausblick;
import org.springframework.stereotype.Component;

/** Die Belege zu einer Lieferung und was ihre Rechnungen über Freigabe und Projekt sagen. */
@Component
@RequiredArgsConstructor
class NachweisBelege {

    private final BelegnetzLader lader;
    private final GeltendeBestellung geltendeBestellung;
    private final LieferantDokumentRepository dokumente;
    private final LieferantDokumentPositionRepository positionen;
    private final RechnungsRueckstellung rueckstellung;

    /** Lieferschein, geltende Auftragsbestätigung, Werkstoffzeugnisse an beiden, Rechnungen; nur sichtbare Arten. */
    List<Dokument> zu(Long lieferungId, Set<LieferantDokumentTyp> sichtbar) {
        Belegnetz netz = lader.zuLieferungen(List.of(lieferungId));
        Optional<Bestellung> bestellung = geltendeBestellung.zu(lieferungId);
        Set<Long> ids = new LinkedHashSet<>(List.of(lieferungId));
        bestellung.ifPresent(b -> ids.add(b.geltende().getId()));
        ids.addAll(netz.verknuepfte(lieferungId, LieferantDokumentTyp.WERKSTOFFZEUGNIS));
        bestellung.ifPresent(b -> b.fassungen().forEach(
                ab -> ids.addAll(netz.verknuepfte(ab.getId(), LieferantDokumentTyp.WERKSTOFFZEUGNIS))));
        ids.addAll(netz.rechnungenZu(lieferungId));

        Map<Long, LieferantDokument> geladen = dokumente.findFuerBestelluebersicht(ids).stream()
                .filter(d -> sichtbar.contains(d.getTyp()))
                .collect(Collectors.toMap(LieferantDokument::getId, Function.identity(), (a, b) -> a));
        Map<Long, Ausblick> ausblick = rueckstellung.ausblick(geladen.values().stream()
                .map(LieferantDokument::getGeschaeftsdaten).filter(Objects::nonNull).toList(), lieferungId);
        return ids.stream().map(geladen::get).filter(Objects::nonNull).map(d -> dokument(d, ausblick.get(d.getId())))
                .toList();
    }

    private static Dokument dokument(LieferantDokument d, Ausblick ausblick) {
        DokumentRef ref = KettenBau.toDokumentRef(d);
        boolean rechnung = d.getTyp() == LieferantDokumentTyp.RECHNUNG;
        ZurueckgestelltDto grund = ausblick == null ? null : ausblick.grund();
        return new Dokument(ref.id, ref.typ, ref.dokumentNummer, ref.dokumentDatum, ref.pdfUrl,
                rechnung ? grund != null : null, grund,
                rechnung ? ausblick != null && ausblick.freiNachKlaerung() : null);
    }

    /**
     * Welche Stellen von {@code lieferung} zum Projekt gehören; leer = alle zeigen. Hat in einer nach Positionen
     * aufgeteilten Rechnung eine Ware kein Ziel (erneut ausgelesen), könnte auch sie zum Projekt gehören.
     */
    Optional<List<Integer>> stellenDesProjekts(Long lieferungId, Long projektId,
                                               List<ProjektAusschnitt.Position> lieferung) {
        List<Long> rechnungen = lader.zuLieferungen(List.of(lieferungId)).rechnungenZu(lieferungId);
        if (rechnungen.isEmpty()) {
            return Optional.empty();
        }
        List<LieferantDokumentPosition> ware = positionen.findeMitZielen(rechnungen).stream()
                .filter(LieferantDokumentPosition::istWare).toList();
        Set<Long> nachPositionen = ware.stream().filter(LieferantDokumentPosition::istZugeordnet)
                .map(p -> p.getGeschaeftsdokument().getId()).collect(Collectors.toSet());
        if (ware.stream().anyMatch(p -> !p.istZugeordnet()
                && nachPositionen.contains(p.getGeschaeftsdokument().getId()))) {
            return Optional.empty();
        }
        return ProjektAusschnitt.stellen(lieferung, ware.stream().map(NachweisBelege::alsZeile).toList(),
                ware.stream().filter(p -> p.anteilFuerProjekt(projektId).isPresent())
                        .map(NachweisBelege::alsZeile).toList());
    }

    private static GespeichertePosition alsZeile(LieferantDokumentPosition p) {
        return new GespeichertePosition(p.getId(), p.getGeschaeftsdokument().getId(), p.getPositionsArt(),
                p.getExterneArtikelnummer(), p.getBezeichnung(), p.getMenge(), p.getMengeneinheit(), p.getWerkstoff(),
                p.getCharge(), p.getAbmessung());
    }
}
