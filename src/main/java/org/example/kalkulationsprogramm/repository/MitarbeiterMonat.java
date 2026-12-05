package org.example.kalkulationsprogramm.repository;

/** Ein Monat eines Mitarbeiters (Jahr steht in der Abfrage), z. B. „hat Abrechnung mit Brutto“. */
public record MitarbeiterMonat(Long mitarbeiterId, Integer monat) {
}
