package org.example.kalkulationsprogramm.dto.bgbescheid;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Früherer Stand eines BG-Beitragsbescheids.
 *
 * @param ersetztVon wer diesen Stand ersetzt hat (Anzeigename); {@code null} = unbekannt
 */
public record BgBescheidFassungDto(Long id, int jahr, BigDecimal beitrag, BigDecimal lohnsumme,
        BigDecimal satzProzent, String pdfName, LocalDateTime ersetztAm, String ersetztVon) {
}
