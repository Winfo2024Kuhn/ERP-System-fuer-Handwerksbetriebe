package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Projekt.TopKundeDto;
import org.example.kalkulationsprogramm.service.steuer.ProjektNettopreise;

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
     * @param rechnungen  bereits auf den gewählten Zeitraum (Jahr oder Monat) begrenzt
     * @param nettopreise rechnen den Bruttopreis der Projekte auf netto um
     */
    static List<TopKundeDto> berechne(List<UmsatzRechnung> rechnungen, ProjektNettopreise nettopreise) {
        Map<Long, Summe> jeKunde = new LinkedHashMap<>();
        for (UmsatzRechnung rechnung : rechnungen) {
            Kunde kunde = rechnung.kunde();
            Projekt projekt = rechnung.projekt();
            if (kunde == null || kunde.getId() == null || (projekt != null && !projekt.isAbgeschlossen())) {
                continue;
            }
            Summe summe = jeKunde.computeIfAbsent(kunde.getId(), id -> new Summe(id, kunde.getName()));
            summe.netto += rechnung.netto();
            if (projekt != null && projekt.getId() != null && summe.projektIds.add(projekt.getId())) {
                summe.ergebnis += ProjektNachkalkulation.gewinn(projekt, nettopreise);
            }
        }
        return jeKunde.values().stream()
                .sorted(Comparator.comparingDouble((Summe s) -> s.netto).reversed())
                .limit(ANZAHL)
                .map(Summe::alsDto)
                .toList();
    }

    private static final class Summe {
        private final Long kundenId;
        private final String kundenName;
        private final Set<Long> projektIds = new HashSet<>();
        private double netto;
        private double ergebnis;

        private Summe(Long kundenId, String kundenName) {
            this.kundenId = kundenId;
            this.kundenName = kundenName;
        }

        private TopKundeDto alsDto() {
            TopKundeDto dto = new TopKundeDto();
            dto.setKundenId(kundenId);
            dto.setKundenName(kundenName);
            dto.setUmsatzNetto(Math.round(netto * 100d) / 100d);
            dto.setProjektAnzahl(projektIds.size());
            dto.setErgebnisNachkalkulation(ergebnis);
            return dto;
        }
    }
}
