package org.example.kalkulationsprogramm.dto.Projekt;

/**
 * Eine fehlende Lohnabrechnung in der Erfolgsanalyse: für diesen Mitarbeiter und Monat gibt es
 * keine Abrechnung mit Bruttolohn und keinen Vermerk „Kein Lohn in diesem Monat“.
 *
 * @param mitarbeiterName „Vorname Nachname“
 */
public record FehlendeLohnabrechnungDto(Long mitarbeiterId, String mitarbeiterName, int jahr, int monat) {
}
