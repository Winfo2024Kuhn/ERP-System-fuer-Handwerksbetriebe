package org.example.kalkulationsprogramm.dto.dateistaende;

import jakarta.validation.constraints.NotNull;

/** „Frühere Stände aufheben“ ein- oder ausschalten. */
public record StaendeSchaltenDto(@NotNull(message = "Bitte angeben, ob frühere Stände aufgehoben werden sollen.") Boolean aktiv) {
}
