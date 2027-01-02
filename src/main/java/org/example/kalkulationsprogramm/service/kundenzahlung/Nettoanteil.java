package org.example.kalkulationsprogramm.service.kundenzahlung;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Verhältnis von Netto zu Brutto einer Rechnung; teilt einen Abzug in Netto und Umsatzsteuer. */
public record Nettoanteil(BigDecimal netto, BigDecimal brutto) {

    public static final Nettoanteil OHNE_STEUER = new Nettoanteil(BigDecimal.ONE, BigDecimal.ONE);

    /** Netto in {@code betrag}, auf Cent gerundet. */
    public BigDecimal von(BigDecimal betrag) {
        return betrag.multiply(netto).divide(brutto, 2, RoundingMode.HALF_UP);
    }
}
