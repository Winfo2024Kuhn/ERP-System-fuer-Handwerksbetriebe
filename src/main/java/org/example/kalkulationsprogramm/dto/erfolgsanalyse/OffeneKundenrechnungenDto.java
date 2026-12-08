package org.example.kalkulationsprogramm.dto.erfolgsanalyse;

import java.math.BigDecimal;

/**
 * Derzeit nicht bezahlte Kundenrechnungen (unabhängig vom Jahr) für die Erfolgsanalyse.
 *
 * @param anzahl      Zahl der offenen Rechnungen
 * @param summeBrutto offener Betrag brutto (Rechnungsbetrag abzüglich Gutschriften), 2 Stellen
 */
public record OffeneKundenrechnungenDto(long anzahl, BigDecimal summeBrutto) {
}
