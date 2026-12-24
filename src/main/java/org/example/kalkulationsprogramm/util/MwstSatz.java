package org.example.kalkulationsprogramm.util;

import java.math.BigDecimal;
import java.util.List;

/**
 * Rechnet einen MwSt-Satz zwischen Prozent (19) und Anteil (0,19) um, wenn die Einheit nicht sicher ist.
 *
 * <p>Am {@code Beleg} und an der {@code BelegPosition} steht Prozent, am {@code LieferantGeschaeftsdokument} der Anteil;
 * auch die KI-Auslesung liefert den Anteil. Beide Methoden erkennen die Einheit am Wert (unter 1 = Anteil), nehmen also
 * auch einen schon passenden Satz an. {@code null} bleibt {@code null}, 0 bleibt 0.
 *
 * <p>Ist die Quelle sicher Prozent (E-Rechnung im {@code ZugferdExtractorService}), wird dort direkt durch 100 geteilt:
 * Sätze unter 1 % sähen hier wie ein Anteil aus.
 */
public final class MwstSatz {

    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);
    private static final List<BigDecimal> BEKANNTE_PROZENTSAETZE =
            List.of(BigDecimal.ZERO, BigDecimal.valueOf(7), BigDecimal.valueOf(19));

    /**
     * Anteile, die auch nach dem Runden auf zwei Stellen eindeutig 7 % und 19 % sind. Ein gespeichertes 0,11 kann
     * dagegen 10,7 oder 11 % gewesen sein.
     */
    public static final List<BigDecimal> EINDEUTIGE_ANTEILE = List.of(new BigDecimal("0.07"), new BigDecimal("0.19"));

    private MwstSatz() {
    }

    /** 0,19 → 19; 19 bleibt 19. Vor dem Runden auf die Spalte aufrufen (0,107 → 10,7). */
    public static BigDecimal alsProzent(BigDecimal satz) {
        return istAnteil(satz) ? satz.multiply(HUNDERT) : satz;
    }

    /**
     * 19 → 0,19; 0,19 bleibt 0,19. Das Vorzeichen bleibt (-19 → -0,19): Ein negativer Satz ist ein Lesefehler, darf aber
     * nicht am Wertebereich der Spalte {@code numeric(5,4)} scheitern.
     */
    public static BigDecimal alsAnteil(BigDecimal satz) {
        return satz != null && satz.abs().compareTo(BigDecimal.ONE) >= 0 ? satz.movePointLeft(2) : satz;
    }

    /** Größer 0 und kleiner 1: Der Satz steht als Anteil da (0,19). */
    public static boolean istAnteil(BigDecimal satz) {
        return satz != null && satz.signum() > 0 && satz.compareTo(BigDecimal.ONE) < 0;
    }

    /** 0,07 oder 0,19: Der Satz lässt sich ohne Raten in Prozent umrechnen. */
    public static boolean istEindeutigerAnteil(BigDecimal satz) {
        return satz != null && EINDEUTIGE_ANTEILE.stream().anyMatch(s -> s.compareTo(satz) == 0);
    }

    /** Sätze, die Kasse und DATEV-Export kennen: 0, 7 und 19 Prozent. Erwartet Prozent, rechnet nicht um. */
    public static boolean istBekannterProzentsatz(BigDecimal prozent) {
        return prozent != null && BEKANNTE_PROZENTSAETZE.stream().anyMatch(s -> s.compareTo(prozent) == 0);
    }
}
