package org.example.kalkulationsprogramm.dto.festekosten;

import java.math.BigDecimal;
import java.util.List;

/**
 * Vorschläge für feste Kosten aus der neuesten Summen- und Saldenliste mit Zeilen.
 *
 * @param quelle Jahr und Monat dieser BWA; {@code null}, wenn es keine gibt (dann ist die Liste leer)
 */
public record FesteKostenVorschlaegeDto(Quelle quelle, List<Vorschlag> vorschlaege) {

    /** @param bisMonat Monat der BWA (Jahreswerte ohne Monat = 12) */
    public record Quelle(int jahr, int bisMonat) {
    }

    /**
     * @param bezeichnung      lesbarer Name des Kontos
     * @param betragBisher     Betrag seit Jahresbeginn
     * @param monate           Anzahl Monate seit Jahresbeginn (= {@code quelle.bisMonat})
     * @param betragJeMonat    betragBisher / monate, 2 Stellen
     * @param meistMitRechnung kommt meist schon als Eingangsrechnung ins Programm (Doppelzählung vermeiden)
     */
    public record Vorschlag(String kontonummer, String bezeichnung, String kostengruppe, BigDecimal betragBisher,
            int monate, BigDecimal betragJeMonat, boolean meistMitRechnung) {
    }
}
