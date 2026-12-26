package org.example.kalkulationsprogramm.dto.abwesenheit;

import java.time.LocalDate;

/** Nur der Zeitraum einer eingeschalteten Abwesenheit, die läuft oder noch kommt. */
public record AbwesenheitZeitraumDto(LocalDate von, LocalDate bis, AbwesenheitStatus status) {
}
