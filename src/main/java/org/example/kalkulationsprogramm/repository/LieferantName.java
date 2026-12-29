package org.example.kalkulationsprogramm.repository;

/** Name und Kurzname eines Lieferanten für den Namensvergleich, ohne die ganze Stammdatenzeile zu laden. */
public record LieferantName(Long id, String name, String alias) {
}
