package org.example.kalkulationsprogramm.dto.offeneposten;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Body von {@code POST /api/offene-posten/eingang/sammelueberweisung}: je Rechnung optional ein
 * geänderter Betrag; ohne Betrag gilt der berechnete aus der Vorschau.
 */
public record SammelueberweisungAnfrage(LocalDate ausfuehrungsdatum, List<Posten> posten) {

    public record Posten(Long id, BigDecimal betrag) {
    }
}
