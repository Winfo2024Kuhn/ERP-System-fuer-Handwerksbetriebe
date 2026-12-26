package org.example.kalkulationsprogramm.dto.abwesenheit;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.dto.Postfach.PostfachRefDto;

/**
 * Abwesenheit des Betriebs. {@code allePostfaecher=false} ohne Postfächer gibt es nur im Altbestand: Sie gilt für das
 * Standard-Konto aus den Einstellungen.
 */
public record BetriebsAbwesenheitDto(Long id, LocalDate von, LocalDate bis, boolean aktiv, AbwesenheitStatus status,
        String betreff, String nachricht, boolean signaturAnhaengen, String titel, boolean allePostfaecher,
        List<PostfachRefDto> postfaecher) {
}
