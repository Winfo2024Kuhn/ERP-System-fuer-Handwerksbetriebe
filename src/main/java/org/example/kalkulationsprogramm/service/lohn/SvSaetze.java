package org.example.kalkulationsprogramm.service.lohn;

import java.math.BigDecimal;

/**
 * Sozialversicherungs-Sätze zu einem Stichtag (Prozent, aus {@code sv_satz}). Gesamtsätze
 * für KV, PV, RV und AV (der Arbeitgeber trägt die Hälfte), Minijob-Pauschalen des
 * Arbeitgebers und die Umlagen U1, U2 und Insolvenzgeld. Reine Klasse.
 */
public record SvSaetze(BigDecimal kvGesamt, BigDecimal pvGesamt, BigDecimal rvGesamt, BigDecimal avGesamt,
        BigDecimal minijobAgKv, BigDecimal minijobAgRv, BigDecimal minijobAgPauschal,
        BigDecimal u1, BigDecimal u2, BigDecimal insolvenzgeldUmlage) {

    /** Alle Sätze 0 % – wenn noch keine Sätze gepflegt sind. */
    public static SvSaetze leer() {
        BigDecimal n = BigDecimal.ZERO;
        return new SvSaetze(n, n, n, n, n, n, n, n, n, n);
    }
}
