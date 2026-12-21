package org.example.kalkulationsprogramm.dto.offeneposten;

import java.math.BigDecimal;

/** {@code PATCH /api/offene-posten/eingang/{id}/gezahlt}: Betrag einer schon bezahlten Rechnung ändern. */
public record GezahltAnfrage(BigDecimal gezahltBrutto) {
}
