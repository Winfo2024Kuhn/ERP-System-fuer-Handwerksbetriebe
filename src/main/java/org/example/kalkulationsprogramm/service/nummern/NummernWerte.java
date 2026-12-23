package org.example.kalkulationsprogramm.service.nummern;

import java.time.LocalDate;

/**
 * Was in die Platzhalter eines Musters eingesetzt wird.
 *
 * @param tag          für Jahr und Monat
 * @param kundennummer für {KN}; {@code null}, wenn das Muster sie nicht braucht
 * @param kundenzahl   für {KJ}, „Kunde im Jahr“
 * @param zahl         laufende Zahl für {NR}
 */
public record NummernWerte(LocalDate tag, String kundennummer, long kundenzahl, long zahl) {
}
