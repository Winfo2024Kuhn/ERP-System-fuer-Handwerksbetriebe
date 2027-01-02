package org.example.kalkulationsprogramm.dto.Benachrichtigung;

/**
 * Eine Kategorie der Glocke; {@code count} zählt nur Einträge, die der Benutzer noch nicht erledigt hat.
 *
 * @param zuTunCount wie viele davon Aufgaben sind, der Rest sind Neuigkeiten
 */
public record BenachrichtigungKategorieDto(
        String type,
        String label,
        int count,
        int zuTunCount,
        String icon,
        String link) {
}
