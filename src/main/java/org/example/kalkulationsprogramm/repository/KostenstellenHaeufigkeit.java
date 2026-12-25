package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;

/** Wie oft eine aktive Kostenstelle bei einem Lieferanten zugeordnet wurde und wann zuletzt. */
public record KostenstellenHaeufigkeit(Long lieferantId, Long kostenstelleId, String bezeichnung, Long anzahl,
                                       LocalDate zuletzt) {
}
