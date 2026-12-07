package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

import org.example.kalkulationsprogramm.repository.LohnsummeJeMonat;
import org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetze;

/**
 * Tatsächlich gezahlte Löhne eines Jahres je Monat: Brutto aus den Lohnabrechnungen plus
 * Arbeitgeberanteil Sozialversicherung plus BG-Anteil. Kein kalkulatorischer Inhaberlohn, keine
 * Hochrechnung aus dem Stundenlohn. Reine Klasse.
 *
 * <p>BG-Anteil: Gibt es für das Jahr einen Beitragsbescheid, ist die Summe des BG-Anteils über alle
 * Monate genau der Beitrag laut Bescheid – verteilt nach dem Bruttolohn der Monate (Anteil = Beitrag ×
 * Brutto des Monats ÷ Brutto des Jahres, auf Cent gerundet), der Rundungsrest geht in den letzten Monat
 * mit Brutto. Ohne Brutto im Jahr entfällt der BG-Anteil. Ohne Bescheid: Satz × Brutto
 * ({@link LohnnebenkostenSaetze#bgBeitrag}).</p>
 *
 * @param jahr     Kalenderjahr
 * @param jeMonat  Lohnkosten je Monat (1–12); nur Monate mit mindestens einer Abrechnung mit Bruttolohn
 */
public record LohnkostenJahr(int jahr, Map<Integer, BigDecimal> jeMonat) {

    public LohnkostenJahr {
        jeMonat = Map.copyOf(jeMonat);
    }

    /**
     * Rechnet die Lohnsummen eines Jahres in Lohnkosten je Monat um.
     *
     * @param bgBeitragLautBescheid Beitrag laut BG-Bescheid des Jahres; {@code null} = kein Bescheid
     */
    public static LohnkostenJahr aus(int jahr, Collection<LohnsummeJeMonat> summen, LohnnebenkostenSaetze saetze,
            BigDecimal bgBeitragLautBescheid) {
        boolean mitBescheid = bgBeitragLautBescheid != null;
        Map<Integer, BigDecimal> jeMonat = new TreeMap<>();
        Map<Integer, BigDecimal> bruttoJeMonat = new TreeMap<>();
        for (LohnsummeJeMonat summe : summen) {
            if (!gueltig(summe)) {
                continue;
            }
            BigDecimal brutto = summe.bruttoSumme();
            BigDecimal kosten = brutto
                    .add(saetze.agAnteilSv(brutto, summe.beschaeftigungsart(), summe.kkZusatzbeitragProzent()));
            if (!mitBescheid) {
                kosten = kosten.add(saetze.bgBeitrag(brutto));
            }
            jeMonat.merge(summe.monat(), kosten, BigDecimal::add);
            bruttoJeMonat.merge(summe.monat(), brutto, BigDecimal::add);
        }
        if (mitBescheid) {
            verteileBeitrag(bgBeitragLautBescheid, bruttoJeMonat).forEach((monat, anteil) ->
                    jeMonat.merge(monat, anteil, BigDecimal::add));
        }
        return new LohnkostenJahr(jahr, jeMonat);
    }

    /** Beitrag nach Brutto auf die Monate; Summe = Beitrag auf den Cent. Ohne Brutto im Jahr leer. */
    private static Map<Integer, BigDecimal> verteileBeitrag(BigDecimal beitrag, Map<Integer, BigDecimal> bruttoJeMonat) {
        Map<Integer, BigDecimal> anteile = new TreeMap<>();
        BigDecimal bruttoJahr = bruttoJeMonat.values().stream()
                .filter(b -> b.signum() > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (bruttoJahr.signum() <= 0) {
            return anteile;
        }
        Integer letzterMonat = null;
        BigDecimal verteilt = BigDecimal.ZERO;
        for (Map.Entry<Integer, BigDecimal> monat : bruttoJeMonat.entrySet()) {
            if (monat.getValue().signum() <= 0) {
                continue;
            }
            BigDecimal anteil = beitrag.multiply(monat.getValue()).divide(bruttoJahr, 2, RoundingMode.HALF_UP);
            anteile.put(monat.getKey(), anteil);
            verteilt = verteilt.add(anteil);
            letzterMonat = monat.getKey();
        }
        anteile.merge(letzterMonat, beitrag.subtract(verteilt), BigDecimal::add);
        return anteile;
    }

    private static boolean gueltig(LohnsummeJeMonat summe) {
        return summe != null && summe.bruttoSumme() != null && summe.monat() != null
                && summe.monat() >= 1 && summe.monat() <= 12;
    }

    /** Lohnkosten des Monats; ohne Abrechnung 0. */
    public double betrag(int monat) {
        BigDecimal wert = jeMonat.get(monat);
        return wert != null ? wert.doubleValue() : 0d;
    }
}
