package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;

/**
 * Eine Zeile aus {@link BelegausgabenRepository#summeJeMonat}: Kassenbons und Barausgaben eines Monats.
 *
 * @param netto  Firmenanteil ohne Umsatzsteuer; Belege ohne Nettobetrag zählen darin mit dem Bruttobetrag
 * @param brutto Firmenanteil mit Umsatzsteuer; Belege ohne Bruttobetrag zählen darin mit dem Nettobetrag
 */
public record BelegausgabenJeMonat(Integer monat, BigDecimal netto, BigDecimal brutto) {
}
