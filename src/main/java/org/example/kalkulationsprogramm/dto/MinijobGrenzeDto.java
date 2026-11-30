package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine Minijob-Grenze für {@code /api/lohn-stammdaten/minijob-grenzen}.
 *
 * @param id          leer im Request (POST/PUT nehmen nur gueltigAb und betragMonat)
 * @param gueltigAb   ab diesem Tag gilt die Grenze
 * @param betragMonat Euro je Monat
 */
public record MinijobGrenzeDto(Long id, LocalDate gueltigAb, BigDecimal betragMonat) {
}
