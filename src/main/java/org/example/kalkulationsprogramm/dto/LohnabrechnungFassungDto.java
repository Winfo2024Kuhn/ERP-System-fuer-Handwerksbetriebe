package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Frühere Fassung einer Lohnabrechnung für „Frühere Fassungen“ im Bearbeiten-Dialog.
 *
 * @param ersetztAm   wann dieser Stand ersetzt wurde
 * @param ersetztVon  wer ihn ersetzt hat, sonst {@code null}
 * @param hatPdf      gab es damals eine PDF?
 * @param downloadUrl {@code /api/lohnabrechnungen/fassungen/{id}/download} oder {@code null} ohne PDF
 */
public record LohnabrechnungFassungDto(
        Long id,
        LocalDateTime ersetztAm,
        String ersetztVon,
        BigDecimal bruttolohn,
        BigDecimal nettolohn,
        String originalDateiname,
        boolean hatPdf,
        String downloadUrl) {
}
