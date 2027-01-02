package org.example.kalkulationsprogramm.dto.Skonto;

import java.math.BigDecimal;

/**
 * Skonto, das dem Kunden in einem früheren Dokument des Vorgangs zugesagt ist.
 *
 * @param dokumentArt Bezeichnung, z. B. „Angebot“
 */
public record SkontoZusageDto(String dokumentNummer, String dokumentArt, BigDecimal prozent, Integer tage) {
}
