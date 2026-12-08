package org.example.kalkulationsprogramm.service.verrechnungslohn;

import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/**
 * Der Satz eines Arbeitsgangs, der für ein Jahr gilt (Stundensatz-Rechner): Satz des Jahres
 * (jüngste ID), sonst der jüngste Satz des jüngsten früheren Jahres, sonst der des frühesten
 * späteren Jahres. Rein, ohne Spring.
 *
 * <p>Weicht (ohne festgehaltenen fachlichen Grund) vom Buchen von Zeiten ab
 * ({@link org.example.kalkulationsprogramm.service.zeitbuchung.ZeitbuchungBearbeitung}: Satz des
 * Buchungsjahres, sonst der nächste spätere, sonst der neueste überhaupt).</p>
 *
 * @param satz             geltender Satz; {@code null} = gar keiner
 * @param ausJahr          Jahr, aus dem der Satz stammt; {@code null} ohne Satz
 * @param eintragDesJahres Eintrag genau für das Jahr (zum Überschreiben); {@code null}, wenn keiner
 */
record GeltenderSatz(BigDecimal satz, Integer ausJahr, ArbeitsgangStundensatz eintragDesJahres) {

    private static final Comparator<ArbeitsgangStundensatz> NACH_ID =
            Comparator.comparing(s -> s.getId() == null ? Long.MIN_VALUE : s.getId());

    static GeltenderSatz fuer(List<ArbeitsgangStundensatz> saetze, int jahr) {
        ArbeitsgangStundensatz desJahres = saetze.stream().filter(s -> s.getJahr() == jahr)
                .max(NACH_ID).orElse(null);
        if (desJahres != null) {
            return new GeltenderSatz(desJahres.getSatz(), jahr, desJahres);
        }
        ArbeitsgangStundensatz frueher = saetze.stream().filter(s -> s.getJahr() < jahr)
                .max(Comparator.comparingInt(ArbeitsgangStundensatz::getJahr).thenComparing(NACH_ID)).orElse(null);
        if (frueher != null) {
            return new GeltenderSatz(frueher.getSatz(), frueher.getJahr(), null);
        }
        return saetze.stream().filter(s -> s.getJahr() > jahr)
                .min(Comparator.comparingInt(ArbeitsgangStundensatz::getJahr).thenComparing(NACH_ID.reversed()))
                .map(s -> new GeltenderSatz(s.getSatz(), s.getJahr(), null))
                .orElse(new GeltenderSatz(null, null, null));
    }
}
