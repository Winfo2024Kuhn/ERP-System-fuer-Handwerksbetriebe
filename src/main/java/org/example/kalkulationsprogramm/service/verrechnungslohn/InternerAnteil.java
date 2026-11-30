package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.InterneQuelle;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Interner Anteil einer Person (Fachregel 12, docs/stundensatz-rechner-api.md): ab
 * {@value #MINDESTSTUNDEN} gebuchten Arbeitsstunden ihr eigener Anteil interner Buchungen, sonst die
 * eingestellte Quote. Rein, ohne Spring.
 *
 * @param quelle  woher der Anteil kommt
 * @param anteil  Anteil 0–1 (volle Genauigkeit zum Rechnen)
 * @param prozent Anteil in Prozent, eine Nachkommastelle (Anzeige)
 */
record InternerAnteil(InterneQuelle quelle, BigDecimal anteil, BigDecimal prozent) {

    static final int MINDESTSTUNDEN = 20;
    static final InternerAnteil KEINE = new InternerAnteil(InterneQuelle.KEINE, BigDecimal.ZERO, BigDecimal.ZERO);
    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    /** Laufendes Jahr: eigener Anteil ab 20 gebuchten Stunden, sonst die eingestellte Quote. */
    static InternerAnteil hochrechnung(BigDecimal produktiv, BigDecimal intern, BigDecimal quote) {
        BigDecimal summe = produktiv.add(intern);
        if (summe.compareTo(BigDecimal.valueOf(MINDESTSTUNDEN)) < 0) {
            return new InternerAnteil(InterneQuelle.STANDARD, quote, prozent(quote));
        }
        return ausBuchungen(intern, summe);
    }

    /** Rückwirkend: Anteil der gebuchten internen Stunden (0 ohne Buchungen). */
    static InternerAnteil rueckwirkend(BigDecimal produktiv, BigDecimal intern) {
        BigDecimal summe = produktiv.add(intern);
        if (summe.signum() == 0) {
            return new InternerAnteil(InterneQuelle.ZEITBUCHUNGEN, BigDecimal.ZERO, BigDecimal.ZERO);
        }
        return ausBuchungen(intern, summe);
    }

    boolean standard() {
        return quelle == InterneQuelle.STANDARD;
    }

    private static InternerAnteil ausBuchungen(BigDecimal intern, BigDecimal summe) {
        BigDecimal anteil = intern.divide(summe, 10, RoundingMode.HALF_UP);
        return new InternerAnteil(InterneQuelle.ZEITBUCHUNGEN, anteil, prozent(anteil));
    }

    private static BigDecimal prozent(BigDecimal anteil) {
        return anteil.multiply(HUNDERT).setScale(1, RoundingMode.HALF_UP);
    }
}
