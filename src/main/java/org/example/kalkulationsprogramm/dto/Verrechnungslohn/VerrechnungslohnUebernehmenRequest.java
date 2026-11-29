package org.example.kalkulationsprogramm.dto.Verrechnungslohn;

/**
 * Übernehmen des Stundensatzes eines Jahres auf alle Arbeitsgänge. Den Satz rechnet der Server
 * selbst mit den gespeicherten Einstellungen – der Client schickt nur das Jahr.
 */
public record VerrechnungslohnUebernehmenRequest(Integer jahr) {
}
