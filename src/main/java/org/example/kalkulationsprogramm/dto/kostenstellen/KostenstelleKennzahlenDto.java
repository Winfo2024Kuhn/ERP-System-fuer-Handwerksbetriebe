package org.example.kalkulationsprogramm.dto.kostenstellen;

import java.math.BigDecimal;
import java.util.List;

/**
 * Kennzahlen einer Kostenstelle für ein Jahr (optional einen Monat). Ohne Jahr sind {@code jahr},
 * {@code monat}, {@code summe}, {@code summeVorjahr} und {@code anzahl} {@code null} und die Listen
 * leer – dann gibt es nur die Kostenstelle selbst und {@code anzahlOhneDatum}.
 *
 * @param summeVorjahr    derselbe Zeitraum im Vorjahr
 * @param anzahlOhneDatum Buchungen ohne Dokumentdatum (alle Jahre); sie zählen in keinem Jahr
 * @param monate          mit Jahr immer zwölf Einträge, unabhängig vom gewählten Monat
 * @param lieferanten     höchstens fünf, größte zuerst, im gewählten Zeitraum
 */
public record KostenstelleKennzahlenDto(Kostenstelle kostenstelle, Integer jahr, Integer monat, BigDecimal summe,
        BigDecimal summeVorjahr, Long anzahl, long anzahlOhneDatum, List<Monat> monate, List<Lieferant> lieferanten) {

    public record Kostenstelle(Long id, String bezeichnung, String typ, String beschreibung, boolean aktiv) {
    }

    public record Monat(int monat, BigDecimal summe, BigDecimal summeVorjahr) {
    }

    /** {@code lieferantId} und {@code name} sind {@code null} für Buchungen ohne Lieferant. */
    public record Lieferant(Long lieferantId, String name, BigDecimal summe, long anzahl) {
    }
}
