package org.example.kalkulationsprogramm.dto.Benachrichtigung;

import java.util.List;

/**
 * Inhalt der Benachrichtigungs-Glocke: Gesamtzahl, Aufteilung in Aufgaben und Neuigkeiten, Kategorien mit Zähler und
 * die Einträge, Aufgaben zuerst.
 */
public record BenachrichtigungZusammenfassungDto(
        int totalCount,
        int zuTunCount,
        int neuigkeitenCount,
        List<BenachrichtigungKategorieDto> categories,
        List<BenachrichtigungEintragDto> recentItems) {
}
