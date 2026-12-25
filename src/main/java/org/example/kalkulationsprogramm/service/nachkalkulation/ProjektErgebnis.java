package org.example.kalkulationsprogramm.service.nachkalkulation;

import java.math.BigDecimal;

/**
 * Ergebnis eines Projekts laut Nachkalkulation, alle Werte netto mit zwei Nachkommastellen.
 *
 * @param netto         Auftragspreis netto
 * @param arbeitskosten Stunden × Stundensatz des Arbeitsgangs
 * @param material      Handeinträge, Ware aus dem Lager und zugeordnete Lieferantenrechnungen
 * @param ergebnis      netto − Arbeitskosten − Material
 */
public record ProjektErgebnis(BigDecimal netto, BigDecimal arbeitskosten, BigDecimal material, BigDecimal ergebnis) {
}
