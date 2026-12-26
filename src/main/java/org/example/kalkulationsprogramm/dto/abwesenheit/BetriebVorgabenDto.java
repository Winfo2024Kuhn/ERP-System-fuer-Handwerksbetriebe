package org.example.kalkulationsprogramm.dto.abwesenheit;

import java.util.List;

import org.example.kalkulationsprogramm.dto.Postfach.PostfachRefDto;

/** Was der Benutzer bei einer Abwesenheit des Betriebs wählen darf, samt Vorschlag und Signatur-Vorschau. */
public record BetriebVorgabenDto(boolean allePostfaecherErlaubt, List<PostfachRefDto> postfaecher, String signaturHtml,
        AbwesenheitTextDto vorschlag) {
}
