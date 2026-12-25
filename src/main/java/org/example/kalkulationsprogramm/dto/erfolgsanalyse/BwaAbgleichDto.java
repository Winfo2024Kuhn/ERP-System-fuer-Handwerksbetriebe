package org.example.kalkulationsprogramm.dto.erfolgsanalyse;

import java.math.BigDecimal;

/**
 * „Ergebnis vor Steuern“ seit Jahresbeginn aus der neuesten BWA-Auswertung des Steuerberaters,
 * zum Vergleich mit „Bleibt übrig“ in der Erfolgsanalyse.
 *
 * @param bisMonat Monat der Auswertung (Jahreswerte ohne Monat = 12)
 */
public record BwaAbgleichDto(int jahr, int bisMonat, BigDecimal ergebnisVorSteuern) {
}
