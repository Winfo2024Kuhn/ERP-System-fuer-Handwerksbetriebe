package org.example.kalkulationsprogramm.dto.Verrechnungslohn;

import java.math.BigDecimal;

/** Eigener Jahresbetrag einer Kostenzeile; {@code null} = wieder automatisch. */
public record GemeinkostenEigenRequest(BigDecimal betragJahr) {
}
