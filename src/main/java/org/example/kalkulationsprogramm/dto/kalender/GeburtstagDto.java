package org.example.kalkulationsprogramm.dto.kalender;

import java.time.LocalDate;

/**
 * Ein Geburtstag im Kalender – bewusst ohne Geburtsjahr und Alter.
 *
 * @param datum Tag im abgefragten Zeitraum (29.02. steht im Nicht-Schaltjahr am 28.02.)
 * @param art   MITARBEITER, KUNDE oder LIEFERANT_ANSPRECHPARTNER
 * @param firma Kundenname bzw. Lieferant, wenn die Person dort Ansprechpartner ist, sonst {@code null}
 */
public record GeburtstagDto(LocalDate datum, String art, String name, String firma,
        Long mitarbeiterId, Long kundeId, Long lieferantId) {
}
