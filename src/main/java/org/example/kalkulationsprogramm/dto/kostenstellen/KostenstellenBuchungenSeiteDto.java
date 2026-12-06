package org.example.kalkulationsprogramm.dto.kostenstellen;

import java.math.BigDecimal;
import java.util.List;

/**
 * Eine Seite der Buchungsliste.
 *
 * @param gesamt        Anzahl aller Treffer des Filters, nicht nur dieser Seite
 * @param summe         Summe von {@code betragImZeitraum} über alle Treffer
 * @param lieferantName Name des gefilterten Lieferanten; {@code null} ohne Lieferant-Filter oder
 *                      wenn es den Lieferanten nicht gibt
 */
public record KostenstellenBuchungenSeiteDto(List<KostenstellenBuchungDto> eintraege, long gesamt, BigDecimal summe,
        int seite, int seitenGroesse, String lieferantName) {
}
