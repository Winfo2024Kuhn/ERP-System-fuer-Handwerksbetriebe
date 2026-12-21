package org.example.kalkulationsprogramm.dto.offeneposten;

import java.math.BigDecimal;

/**
 * {@code PUT /api/offene-posten/eingang/{id}/bezahlt}: Haken setzen ({@code bezahlt = true}, optional mit dem
 * tatsächlich gezahlten Bruttobetrag) oder herausnehmen.
 */
public record BezahltAnfrage(Boolean bezahlt, BigDecimal gezahltBrutto) {
}
