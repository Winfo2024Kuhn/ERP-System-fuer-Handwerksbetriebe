package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;

/**
 * Mitarbeiter, für den jeden Monat eine Lohnabrechnung erwartet wird: aktiv, ein Mensch, kein
 * sozialversicherungsfreier Geschäftsführer und kein Inhaber (Haken „Geschäftsführer“ ohne
 * Sozialversicherungspflicht). Nur die Felder, die die Lückenprüfung braucht.
 */
public record LohnpflichtigePerson(Long id, String vorname, String nachname, LocalDate eintrittsdatum) {
}
