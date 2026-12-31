package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;

/**
 * Eine Lohnzahlung aus der Kasse.
 *
 * @param fuerMonat Monat (JJJJ-MM) laut {@code ehegattengehalt_zahlung}; {@code null} bei älteren Buchungen
 */
public record LohnBarausgabe(LocalDate datum, String fuerMonat) {
}
