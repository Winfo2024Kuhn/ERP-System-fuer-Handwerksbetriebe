package org.example.kalkulationsprogramm.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition.Zielstand;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.zeugnis.PositionsWiederfinden;
import org.example.kalkulationsprogramm.service.zeugnis.PositionsWiederfinden.Zeile;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Rettet eine Aufteilung nach Positionen über das erneute Auslesen (Issue #660): Erst {@link #merke} die alten Ziele,
 * dann Positionen ersetzen, dann {@link #uebernimm} sie auf die neuen. Was {@link PositionsWiederfinden} nicht
 * eindeutig wiedererkennt, bleibt ohne Ziel, und der Beleg bekommt {@code aufteilungPruefenSeit}. Die gespeicherten
 * Beträge je Projekt ändert das Auslesen nie.
 *
 * <p>Läuft in der Transaktion von {@link LieferantDokumentPositionService#ersetzePositionen}.
 */
@Component
@RequiredArgsConstructor
public class AufteilungsUebernahme {

    private final LieferantDokumentPositionRepository positionen;
    private final LieferantDokumentProjektAnteilRepository anteile;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumente;
    private final Clock uhr;

    /** Eine Zeile vor dem Auslesen, als Werte: Die Entity gibt es nach dem Löschen nicht mehr. */
    private record AlteZeile(Zeile zeile, boolean ware, Zielstand ziele, Set<Long> bezug) {

        private static AlteZeile von(LieferantDokumentPosition p) {
            return new AlteZeile(Zeile.von(p), p.istWare(), p.istZugeordnet() ? p.zielstand() : null,
                    Set.copyOf(p.getBezugPositionIds()));
        }

        private Long id() {
            return zeile.merkmale().id();
        }
    }

    /** Der Stand vor dem Auslesen. {@code betraegePassten} rechnet schon mit den neuen Belegbeträgen. */
    public static final class Bisher {
        private final List<AlteZeile> zeilen;
        private final boolean betraegePassten;

        private Bisher(List<AlteZeile> zeilen, boolean betraegePassten) {
            this.zeilen = zeilen;
            this.betraegePassten = betraegePassten;
        }
    }

    /** Vor dem Löschen aufrufen. Leer, wenn keine Position ein Ziel hat: Dann gibt es nichts zu übernehmen. */
    Optional<Bisher> merke(LieferantGeschaeftsdokument gd) {
        List<LieferantDokumentPosition> alt = positionen.findByGeschaeftsdokumentId(gd.getId());
        if (alt.stream().noneMatch(LieferantDokumentPosition::istZugeordnet)) {
            return Optional.empty();
        }
        return Optional.of(new Bisher(alt.stream().map(AlteZeile::von).toList(), betraegePassen(gd, alt)));
    }

    /** @param neu die gespeicherten neuen Positionen in Belegreihenfolge; leer, wenn es keine mehr gibt */
    void uebernimm(LieferantGeschaeftsdokument gd, Bisher bisher, List<LieferantDokumentPosition> neu) {
        Map<Long, Long> gefunden = PositionsWiederfinden.finde(
                bisher.zeilen.stream().map(AlteZeile::zeile).toList(), neu.stream().map(Zeile::von).toList());
        Map<Long, LieferantDokumentPosition> neuNachId = neu.stream()
                .collect(Collectors.toMap(LieferantDokumentPosition::getId, p -> p));
        boolean zielVerloren = false;
        for (AlteZeile alt : bisher.zeilen) {
            LieferantDokumentPosition jetzt = neuNachId.get(gefunden.get(alt.id()));
            if (jetzt == null) {
                zielVerloren |= alt.ziele() != null;
            } else if (alt.ware()) {
                uebernimmZiele(alt, jetzt);
            } else {
                uebernimmBezug(alt, jetzt, gefunden);
            }
        }
        boolean betraegePassen = betraegePassen(gd, neu);
        if (istUnvollstaendig(neu) || !betraegePassen) {
            setzeHinweis(gd, zielVerloren || bisher.betraegePassten && !betraegePassen);
        }
    }

    /**
     * Die Positionen bleiben stehen, aber die Belegbeträge können neu sein. Passen die gebuchten Anteile nicht mehr
     * zur Aufteilung, wird das gemeldet; ein schon offener Hinweis bleibt, wie er ist.
     */
    void pruefeBetraege(LieferantGeschaeftsdokument gd) {
        List<LieferantDokumentPosition> zeilen = positionen.findByGeschaeftsdokumentId(gd.getId());
        if (zeilen.stream().anyMatch(LieferantDokumentPosition::istZugeordnet) && !betraegePassen(gd, zeilen)) {
            setzeHinweis(gd, false);
        }
    }

    private static void uebernimmZiele(AlteZeile alt, LieferantDokumentPosition jetzt) {
        if (alt.ziele() != null) {
            jetzt.uebernimmZiele(alt.ziele());
        }
    }

    /** Der Bezug kann von Hand geändert sein und geht deshalb vor, aber nur, wenn er vollständig übertragbar ist. */
    private static void uebernimmBezug(AlteZeile alt, LieferantDokumentPosition jetzt, Map<Long, Long> gefunden) {
        List<Long> bezug = alt.bezug().stream().map(gefunden::get).toList();
        if (bezug.stream().allMatch(Objects::nonNull)) {
            jetzt.getBezugPositionIds().clear();
            jetzt.getBezugPositionIds().addAll(bezug);
        }
    }

    private static boolean istUnvollstaendig(List<LieferantDokumentPosition> neu) {
        return neu.isEmpty() || neu.stream().anyMatch(p -> p.istWare() && !p.istZugeordnet() || !p.gehenTeilmengenAuf());
    }

    private boolean betraegePassen(LieferantGeschaeftsdokument gd, List<LieferantDokumentPosition> zeilen) {
        List<LieferantDokumentProjektAnteil> gespeichert = anteile.findByDokumentId(gd.getId());
        return AufteilungsBetraege.passenZu(gd, zeilen, gespeichert);
    }

    /** Ein schon offener Hinweis bekommt nur bei einem neuen Verlust einen neuen Zeitpunkt. */
    private void setzeHinweis(LieferantGeschaeftsdokument gd, boolean neuerVerlust) {
        LieferantGeschaeftsdokument gespeichert = geschaeftsdokumente.findById(gd.getId()).orElse(gd);
        if (gespeichert.getAufteilungPruefenSeit() == null || neuerVerlust) {
            // Genauer speichert die Datenbank nicht; sonst unterschiede sich der Schlüssel in der Glocke.
            gespeichert.setAufteilungPruefenSeit(LocalDateTime.now(uhr).truncatedTo(ChronoUnit.MICROS));
        }
        // Der Aufrufer kann ein losgelöstes Objekt haben und es danach noch einmal speichern.
        gd.setAufteilungPruefenSeit(gespeichert.getAufteilungPruefenSeit());
    }
}
