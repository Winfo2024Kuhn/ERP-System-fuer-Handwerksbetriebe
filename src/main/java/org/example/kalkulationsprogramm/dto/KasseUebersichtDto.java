package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Kopf der Seite „Kasse“.
 *
 * @param letzteZaehlung  {@code null}, wenn noch nie gezählt wurde
 * @param ehegattengehalt der älteste offene Monat; {@code null}, wenn keiner fällig ist
 */
public record KasseUebersichtDto(BigDecimal bestand, BigDecimal mindestbestand, boolean mindestbestandUnterschritten,
                                 Zaehlung letzteZaehlung, BarOffen barOffen, Ehegattengehalt ehegattengehalt) {

    public record Zaehlung(LocalDate am, BigDecimal differenz) {
    }

    /** Bar bezahlte Belege, die noch niemand geprüft hat; sie zählen noch nicht zum Bestand. */
    public record BarOffen(long anzahl, BigDecimal summe) {
    }

    /**
     * @param monat       JJJJ-MM
     * @param name        {@code null}, wenn keine Person gewählt ist
     * @param betrag      {@code null}, wenn kein Monatslohn hinterlegt ist
     * @param zahlweg     BAR oder UEBERWEISUNG
     * @param fehlbetrag  was bei Barzahlung bis zum Mindestbestand fehlt, sonst 0
     * @param hindernis   warum sich der Monat noch nicht auszahlen lässt, fertiger Text; sonst {@code null}
     * @param weitereOffen wie viele jüngere Monate außerdem offen sind
     */
    public record Ehegattengehalt(String monat, String name, BigDecimal betrag, LocalDate faelligAm, String zahlweg,
                                  BigDecimal fehlbetrag, String hindernis, int weitereOffen) {
    }
}
