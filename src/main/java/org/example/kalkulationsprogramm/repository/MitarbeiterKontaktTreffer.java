package org.example.kalkulationsprogramm.repository;

/**
 * Ein Treffer aus {@link MitarbeiterRepository#sucheKontakte}: nur Name und E-Mail eines Mitarbeiters
 * für die Empfänger-Vorschläge im E-Mail-Center – bewusst ohne Lohn- oder sonstige Personaldaten.
 */
public record MitarbeiterKontaktTreffer(Long id, String vorname, String nachname, String email) {
}
