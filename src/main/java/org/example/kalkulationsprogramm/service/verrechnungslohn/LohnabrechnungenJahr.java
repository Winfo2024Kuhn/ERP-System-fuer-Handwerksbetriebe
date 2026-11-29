package org.example.kalkulationsprogramm.service.verrechnungslohn;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Lohnabrechnungen einer Person in einem Jahr, zusammengefasst: Summe Brutto und Anzahl
 * verschiedener Monate mit Abrechnung. Grundlage der Hochrechnung im laufenden Jahr
 * (Fachregel 2c in {@code docs/stundensatz-rechner-api.md}). Reine Klasse.
 *
 * @param summeBrutto Summe Brutto aller Abrechnungen des Jahres ({@code null} = keine)
 * @param monate      Anzahl verschiedener Monate mit Abrechnung
 */
public record LohnabrechnungenJahr(BigDecimal summeBrutto, int monate) {

    private static final BigDecimal ZWOELF = BigDecimal.valueOf(12);

    /** Es gibt mindestens einen Monat mit Abrechnung und ein Brutto über 0. */
    public boolean zaehlt() {
        return monate > 0 && summeBrutto != null && summeBrutto.signum() > 0;
    }

    /** Summe × 12 / Monate, kaufmännisch auf 2 Stellen. Nur sinnvoll, wenn {@link #zaehlt()}. */
    public BigDecimal bruttoJahr() {
        return summeBrutto.multiply(ZWOELF).divide(BigDecimal.valueOf(monate), 2, RoundingMode.HALF_UP);
    }
}
