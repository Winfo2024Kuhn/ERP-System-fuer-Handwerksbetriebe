package org.example.kalkulationsprogramm.service.steuer;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Die eine Rechenquelle für Umsatzsteuer auf Ausgangsdokumenten (rein, ohne Spring). Der Satz kommt
 * immer vom Dokument bzw. seiner {@link org.example.kalkulationsprogramm.domain.Steuerart}; fehlt
 * er, gibt es eine Ausnahme statt stiller 19 %.
 */
public final class SteuerRechnung {

    private SteuerRechnung() {
    }

    /** Umsatzsteuer zu einem Nettobetrag, kaufmännisch auf Cent gerundet. */
    public static BigDecimal steuer(BigDecimal netto, BigDecimal satz) {
        return netto.multiply(satz).setScale(2, RoundingMode.HALF_UP);
    }

    /** Bruttobetrag zum Speichern und Anzeigen, kaufmännisch auf Cent gerundet. */
    public static BigDecimal brutto(BigDecimal netto, BigDecimal satz) {
        return netto.add(netto.multiply(satz)).setScale(2, RoundingMode.HALF_UP);
    }

    /** Nettobetrag zu einem Bruttobetrag, auf Cent gerundet; {@code null} ohne Betrag. */
    public static BigDecimal nettoAusBrutto(BigDecimal brutto, BigDecimal satz) {
        return brutto == null ? null : brutto.divide(BigDecimal.ONE.add(satz), 2, RoundingMode.HALF_UP);
    }
}
