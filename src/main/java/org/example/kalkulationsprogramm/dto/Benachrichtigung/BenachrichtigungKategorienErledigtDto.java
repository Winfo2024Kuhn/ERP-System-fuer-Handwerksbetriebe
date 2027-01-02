package org.example.kalkulationsprogramm.dto.Benachrichtigung;

import java.util.List;

/**
 * Ergebnis von „Alle gelesen“.
 *
 * @param erledigt wie viele Neuigkeiten abgehakt wurden
 * @param ids      genau diese Einträge, damit sich der Klick rückgängig machen lässt
 */
public record BenachrichtigungKategorienErledigtDto(int erledigt, List<String> ids) {
}
