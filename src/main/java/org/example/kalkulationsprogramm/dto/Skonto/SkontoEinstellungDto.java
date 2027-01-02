package org.example.kalkulationsprogramm.dto.Skonto;

import java.math.BigDecimal;

/**
 * Skonto-Vorgabe der Firma (Anfrage und Antwort von {@code /api/firma/skonto}).
 *
 * @param modus   AUS, FUER_ALLE oder JE_KUNDE
 * @param prozent {@code null} = keine Vorgabe
 * @param tage    {@code null} = keine Vorgabe
 */
public record SkontoEinstellungDto(String modus, BigDecimal prozent, Integer tage) {
}
