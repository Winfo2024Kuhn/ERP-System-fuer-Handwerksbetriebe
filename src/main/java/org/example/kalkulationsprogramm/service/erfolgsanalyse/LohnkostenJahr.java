package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

import org.example.kalkulationsprogramm.repository.LohnsummeJeMonat;
import org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetze;

/**
 * Tatsächlich gezahlte Löhne eines Jahres je Monat: Brutto aus den Lohnabrechnungen plus
 * Arbeitgeberanteil Sozialversicherung plus BG-Beitrag ({@link LohnnebenkostenSaetze}). Kein
 * kalkulatorischer Inhaberlohn, keine Hochrechnung aus dem Stundenlohn. Reine Klasse.
 *
 * @param jahr     Kalenderjahr
 * @param jeMonat  Lohnkosten je Monat (1–12); nur Monate mit mindestens einer Abrechnung mit Bruttolohn
 */
public record LohnkostenJahr(int jahr, Map<Integer, BigDecimal> jeMonat) {

    public LohnkostenJahr {
        jeMonat = Map.copyOf(jeMonat);
    }

    /** Rechnet die Lohnsummen eines Jahres in Lohnkosten je Monat um. */
    public static LohnkostenJahr aus(int jahr, Collection<LohnsummeJeMonat> summen, LohnnebenkostenSaetze saetze) {
        Map<Integer, BigDecimal> jeMonat = new TreeMap<>();
        for (LohnsummeJeMonat summe : summen) {
            if (!gueltig(summe)) {
                continue;
            }
            BigDecimal brutto = summe.bruttoSumme();
            BigDecimal kosten = brutto
                    .add(saetze.agAnteilSv(brutto, summe.beschaeftigungsart(), summe.kkZusatzbeitragProzent()))
                    .add(saetze.bgBeitrag(brutto));
            jeMonat.merge(summe.monat(), kosten, BigDecimal::add);
        }
        return new LohnkostenJahr(jahr, jeMonat);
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
