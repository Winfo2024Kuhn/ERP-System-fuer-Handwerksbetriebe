package org.example.kalkulationsprogramm.dto.kostenstellen;

import java.math.BigDecimal;

/** Kostenstelle mit den Kosten eines Jahres (optional eines Monats) und dem Vorjahr. */
public record KostenstelleAuswertungDto(
        Long id,
        String bezeichnung,
        String typ,
        String beschreibung,
        boolean istFixkosten,
        boolean istInvestition,
        BigDecimal summeDiesesJahr,
        BigDecimal summeVorjahr,
        long anzahlDiesesJahr) {
}
