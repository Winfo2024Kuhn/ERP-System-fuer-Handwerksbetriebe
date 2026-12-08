package org.example.kalkulationsprogramm.service.festekosten;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.FesteKosten;
import org.example.kalkulationsprogramm.repository.FesteKostenRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Feste Kosten eines Jahres, gleichmäßig auf die Monate verteilt ({@link FesteKostenVerteilung}):
 * je Monat für die Erfolgsanalyse und als Jahressumme je Kostengruppe für den Stundensatz-Rechner.
 * Eine Abfrage je Jahr; gerechnet wird in Java, damit beide Stellen dieselben Cent zeigen.
 */
@Component
public class FesteKostenJeMonat {

    private final FesteKostenRepository repository;

    public FesteKostenJeMonat(FesteKostenRepository repository) {
        this.repository = repository;
    }

    /** Monat (1–12) → Summe der Monatsbeträge; immer alle 12 Monate, ohne Kosten 0.00. */
    @Transactional(readOnly = true)
    public Map<Integer, BigDecimal> jeMonat(int jahr) {
        List<FesteKosten> kosten = imJahr(jahr);
        Map<Integer, BigDecimal> summen = new LinkedHashMap<>();
        for (int monat = 1; monat <= 12; monat++) {
            YearMonth ym = YearMonth.of(jahr, monat);
            summen.put(monat, kosten.stream()
                    .filter(f -> FesteKostenVerteilung.giltIm(ym, f.getAbMonat(), f.getBisMonat()))
                    .map(f -> FesteKostenVerteilung.betragJeMonat(f.getBetrag(), f.getRhythmus()))
                    .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add));
        }
        return summen;
    }

    /** Kostengruppe → Summe der Monatsbeträge aller 12 Monate; nur Gruppen mit Betrag &gt; 0. */
    @Transactional(readOnly = true)
    public Map<BwaKostengruppe, BigDecimal> jahressummeJeGruppe(int jahr) {
        Map<BwaKostengruppe, BigDecimal> summen = new EnumMap<>(BwaKostengruppe.class);
        for (FesteKosten f : imJahr(jahr)) {
            if (f.getKostengruppe() == null) {
                continue;
            }
            BigDecimal jeMonat = FesteKostenVerteilung.betragJeMonat(f.getBetrag(), f.getRhythmus());
            for (int monat = 1; monat <= 12; monat++) {
                if (FesteKostenVerteilung.giltIm(YearMonth.of(jahr, monat), f.getAbMonat(), f.getBisMonat())) {
                    summen.merge(f.getKostengruppe(), jeMonat, BigDecimal::add);
                }
            }
        }
        summen.values().removeIf(b -> b.signum() <= 0);
        return summen;
    }

    private List<FesteKosten> imJahr(int jahr) {
        return repository.geltendZwischen(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 1));
    }
}
