package org.example.kalkulationsprogramm.service.festekosten;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;

import org.example.kalkulationsprogramm.domain.FesteKostenRhythmus;

/**
 * Rechenregeln der festen Kosten (rein, ohne Spring): Ein Betrag wird immer gleichmäßig verteilt
 * (monatlich = Betrag, vierteljährlich = Betrag / 3, jährlich = Betrag / 12, auf Cent gerundet) und
 * zählt nur in Monaten zwischen Beginn und Ende (beide einschließlich, Ende leer = unbegrenzt).
 * Summen über mehrere Monate addieren immer die gerundeten Monatsbeträge, damit Liste,
 * Erfolgsanalyse und Stundensatz-Rechner dieselben Cent zeigen.
 */
public final class FesteKostenVerteilung {

    private FesteKostenVerteilung() {
    }

    /** Monatsbetrag auf 2 Stellen; 0 ohne Betrag oder Rhythmus. */
    public static BigDecimal betragJeMonat(BigDecimal betrag, FesteKostenRhythmus rhythmus) {
        if (betrag == null || rhythmus == null) {
            return BigDecimal.ZERO.setScale(2);
        }
        return betrag.divide(BigDecimal.valueOf(rhythmus.monate()), 2, RoundingMode.HALF_UP);
    }

    /** Zählt der Eintrag im Monat? Beginn und Ende sind jeweils der 1. eines Monats. */
    public static boolean giltIm(YearMonth monat, LocalDate abMonat, LocalDate bisMonat) {
        if (monat == null || abMonat == null) {
            return false;
        }
        YearMonth ab = YearMonth.from(abMonat);
        return !monat.isBefore(ab) && (bisMonat == null || !monat.isAfter(YearMonth.from(bisMonat)));
    }
}
