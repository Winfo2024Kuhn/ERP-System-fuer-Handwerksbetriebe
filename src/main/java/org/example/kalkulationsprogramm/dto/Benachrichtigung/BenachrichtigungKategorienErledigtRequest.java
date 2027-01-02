package org.example.kalkulationsprogramm.dto.Benachrichtigung;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Alle Neuigkeiten ganzer Kategorien abhaken.
 *
 * @param mitarbeiterId Filter der Anzeige wie bei {@code GET /summary}; leer = ohne Filter
 */
public record BenachrichtigungKategorienErledigtRequest(
        @NotEmpty(message = "Bitte mindestens eine Kategorie angeben.")
        @Size(max = 30, message = "Höchstens 30 Kategorien auf einmal.")
        List<@NotNull @Size(max = 40) String> kategorien,
        @Positive(message = "Diesen Mitarbeiter gibt es nicht.") Long mitarbeiterId) {
}
