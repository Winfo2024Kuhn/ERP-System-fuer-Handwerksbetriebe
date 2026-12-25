package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Projekt.TopKundeDto;
import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektErgebnis;

/**
 * Die zehn Kunden mit dem höchsten Nettoumsatz (rein, ohne Spring). Umsatz = Summe der gestellten
 * Rechnungen netto (Gutschriften mindern). Kunde ist der des Dokuments, sonst der des Projekts.
 * Rechnungen laufender Projekte zählen nicht (ihre Abrechnung ist noch unvollständig), Rechnungen
 * ohne Projekt zählen mit. Projektanzahl und Ergebnis der Nachkalkulation nur aus abgeschlossenen
 * Projekten, jedes Projekt einmal.
 */
final class TopKundenRechnung {

    private static final int ANZAHL = 10;

    private TopKundenRechnung() {
    }

    /**
     * @param rechnungen      bereits auf den gewählten Zeitraum (Jahr oder Monat) begrenzt
     * @param nachkalkulation Ergebnis je Projekt-ID; bekommt einmal die Projekte der gezeigten Kunden
     */
    static List<TopKundeDto> berechne(List<UmsatzRechnung> rechnungen,
            Function<Collection<Projekt>, Map<Long, ProjektErgebnis>> nachkalkulation) {
        Map<Long, Summe> jeKunde = new LinkedHashMap<>();
        for (UmsatzRechnung rechnung : rechnungen) {
            Kunde kunde = rechnung.kunde();
            Projekt projekt = rechnung.projekt();
            if (kunde == null || kunde.getId() == null || (projekt != null && !projekt.isAbgeschlossen())) {
                continue;
            }
            Summe summe = jeKunde.computeIfAbsent(kunde.getId(), id -> new Summe(id, kunde.getName()));
            summe.netto += rechnung.netto();
            if (projekt != null && projekt.getId() != null) {
                summe.projekte.putIfAbsent(projekt.getId(), projekt);
            }
        }
        List<Summe> top = jeKunde.values().stream()
                .sorted(Comparator.comparingDouble((Summe s) -> s.netto).reversed())
                .limit(ANZAHL)
                .toList();
        Map<Long, ProjektErgebnis> ergebnisse = nachkalkulation
                .apply(top.stream().flatMap(s -> s.projekte.values().stream()).toList());
        return top.stream().map(s -> s.alsDto(ergebnisse)).toList();
    }

    private static final class Summe {
        private final Long kundenId;
        private final String kundenName;
        private final Map<Long, Projekt> projekte = new LinkedHashMap<>();
        private double netto;

        private Summe(Long kundenId, String kundenName) {
            this.kundenId = kundenId;
            this.kundenName = kundenName;
        }

        private TopKundeDto alsDto(Map<Long, ProjektErgebnis> ergebnisse) {
            TopKundeDto dto = new TopKundeDto();
            dto.setKundenId(kundenId);
            dto.setKundenName(kundenName);
            dto.setUmsatzNetto(Math.round(netto * 100d) / 100d);
            dto.setProjektAnzahl(projekte.size());
            dto.setErgebnisNachkalkulation(projekte.keySet().stream().map(ergebnisse::get).filter(Objects::nonNull)
                    .map(ProjektErgebnis::ergebnis).reduce(BigDecimal.ZERO, BigDecimal::add).doubleValue());
            return dto;
        }
    }
}
