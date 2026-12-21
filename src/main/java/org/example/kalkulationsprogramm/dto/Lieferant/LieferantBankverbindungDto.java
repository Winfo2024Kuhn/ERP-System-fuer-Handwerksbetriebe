package org.example.kalkulationsprogramm.dto.Lieferant;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Bankverbindung eines Lieferanten (Reiter „Bankverbindungen“,
 * {@code /api/lieferanten/{lieferantId}/bankverbindungen}). {@code iban} ohne Leerzeichen;
 * {@code quelle} ist {@code HAND}, {@code KI}, {@code ZUGFERD} oder {@code XRECHNUNG}.
 */
public record LieferantBankverbindungDto(Long id, String iban, String bic, String kontoinhaber, String bankName,
        boolean bestaetigt, LocalDateTime bestaetigtAm, String bestaetigtVon, LocalDate zuletztGesehenAm,
        String quelle, boolean aktiv, boolean standard, LocalDateTime erstelltAm) {
}
