package org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung;

import java.time.LocalDate;

/**
 * Jemand ist seit mindestens vier Wochen krank, ohne dass eine lange Krankheit eingetragen ist.
 *
 * @param mitarbeiterName Vor- und Nachname
 * @param tage            Kalendertage von {@code beginn} bis heute, beide mitgezählt
 */
public record KrankheitVorschlagDto(Long mitarbeiterId, String mitarbeiterName, LocalDate beginn, int tage) {
}
