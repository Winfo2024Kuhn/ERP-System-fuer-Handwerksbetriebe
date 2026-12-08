package org.example.kalkulationsprogramm.dto.festekosten;

import java.math.BigDecimal;

/**
 * Ein Eintrag „feste Kosten“ für die Oberfläche.
 *
 * @param kostengruppeName Anzeigename der Kostengruppe
 * @param abMonat          „YYYY-MM“
 * @param bisMonat         „YYYY-MM“ oder {@code null} = läuft weiter
 * @param betragJeMonat    gleichmäßig verteilter Monatsbetrag, 2 Stellen
 */
public record FesteKostenDto(Long id, String bezeichnung, BigDecimal betrag, String rhythmus, String kostengruppe,
        String kostengruppeName, String abMonat, String bisMonat, String bwaKontonummer, BigDecimal betragJeMonat,
        Long version) {
}
