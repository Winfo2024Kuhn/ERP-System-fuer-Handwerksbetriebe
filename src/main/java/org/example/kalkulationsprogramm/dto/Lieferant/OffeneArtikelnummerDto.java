package org.example.kalkulationsprogramm.dto.Lieferant;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine neue Artikelnummer eines Lieferanten, die noch keinem Artikel zugeordnet ist – gezeigt mit der
 * Position aus dem neuesten Beleg ({@code GET /api/lieferanten/{id}/offene-artikelnummern}).
 *
 * @param dokumentId   der neueste Beleg mit dieser Nummer
 * @param anzahlBelege wie viele Belege die Nummer führen
 * @param vorschlag    passender Artikel dieses Lieferanten, {@code null} = keiner eindeutig genug
 */
public record OffeneArtikelnummerDto(String externeArtikelnummer, String bezeichnung, BigDecimal einzelpreis,
        String preiseinheit, String mengeneinheit, String belegnummer, LocalDate belegDatum, Long dokumentId,
        long anzahlBelege, ArtikelVorschlagDto vorschlag) {
}
