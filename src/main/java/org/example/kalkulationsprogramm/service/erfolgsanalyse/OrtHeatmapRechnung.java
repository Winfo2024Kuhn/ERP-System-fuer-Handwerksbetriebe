package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Projekt.OrtHeatmapDto;

/**
 * Wo die Projekte liegen (rein, ohne Spring): je Ort (PLZ + Ort des Projektkunden) die Zahl der Projekte
 * und der Nettoumsatz ihrer gestellten Rechnungen. Nur Rechnungen mit Projekt; sortiert nach Projekten.
 */
final class OrtHeatmapRechnung {

    private static final String UNBEKANNT = "Unbekannter Ort";

    private OrtHeatmapRechnung() {
    }

    /** @param rechnungen bereits auf den gewählten Zeitraum (Jahr oder Monat) begrenzt */
    static List<OrtHeatmapDto> berechne(List<UmsatzRechnung> rechnungen) {
        Map<String, Ort> orte = new LinkedHashMap<>();
        for (UmsatzRechnung rechnung : rechnungen) {
            Projekt projekt = rechnung.projekt();
            if (projekt == null) {
                continue;
            }
            Kunde kunde = projekt.getKundenId();
            String ort = kunde == null || kunde.getOrt() == null || kunde.getOrt().isBlank() ? UNBEKANNT
                    : kunde.getOrt().trim();
            String plz = kunde == null || kunde.getPlz() == null ? "" : kunde.getPlz().trim();
            Ort eintrag = orte.computeIfAbsent((plz + "|" + ort).toLowerCase(Locale.ROOT), k -> new Ort(plz, ort));
            eintrag.zaehle(projekt);
            eintrag.umsatz += rechnung.netto();
        }
        long gesamt = orte.values().stream().mapToLong(o -> o.projekte).sum();
        return orte.values().stream()
                .sorted(Comparator.comparingLong((Ort o) -> o.projekte).reversed())
                .map(o -> o.alsDto(gesamt))
                .toList();
    }

    private static final class Ort {
        private final String plz;
        private final String ort;
        private final Set<Long> projektIds = new HashSet<>();
        private long projekte;
        private double umsatz;

        private Ort(String plz, String ort) {
            this.plz = plz;
            this.ort = ort;
        }

        private void zaehle(Projekt projekt) {
            if (projekt.getId() == null || projektIds.add(projekt.getId())) {
                projekte++;
            }
        }

        private OrtHeatmapDto alsDto(long gesamt) {
            OrtHeatmapDto dto = new OrtHeatmapDto();
            dto.setPlz(plz);
            dto.setOrt(ort);
            dto.setProjekte(projekte);
            dto.setUmsatz(Math.round(umsatz * 100d) / 100d);
            dto.setAnteil(gesamt > 0 ? (double) projekte / gesamt : 0d);
            return dto;
        }
    }
}
