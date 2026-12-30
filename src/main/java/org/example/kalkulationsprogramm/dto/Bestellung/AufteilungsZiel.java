package org.example.kalkulationsprogramm.dto.Bestellung;

import java.math.BigDecimal;

/**
 * Projekt oder Kostenstelle mit dem Betrag, der dorthin gutgeschrieben wird.
 *
 * @param betrag immer positiv; gespeichert wird er als Minderung
 */
public record AufteilungsZiel(Long projektId, String projektName, String projektAuftragsnummer, String projektKunde,
        Long kostenstelleId, String kostenstelleName, BigDecimal betrag) {
}
