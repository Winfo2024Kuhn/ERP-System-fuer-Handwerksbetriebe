package org.example.kalkulationsprogramm.dto.bgbescheid;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Ein BG-Beitragsbescheid für die Oberfläche (Firma → Firmeninformationen → Unfallversicherung).
 *
 * @param satzProzent     Beitrag ÷ Lohnsumme × 100, vier Nachkommastellen
 * @param pdfName         Dateiname der PDF zur Anzeige; {@code null} ohne PDF
 * @param geaendertVon    wer zuletzt eingetragen oder korrigiert hat; {@code null} = unbekannt
 * @param anzahlFassungen wie oft der Bescheid schon korrigiert wurde (frühere Stände)
 */
public record BgBescheidDto(Long id, int jahr, BigDecimal beitrag, BigDecimal lohnsumme, BigDecimal satzProzent,
        String pdfName, LocalDateTime eingetragenAm, LocalDateTime geaendertAm, String geaendertVon,
        long anzahlFassungen) {
}
