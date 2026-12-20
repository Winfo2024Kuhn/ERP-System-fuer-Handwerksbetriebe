package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine offene Artikelnummer eines Lieferanten, gezeigt mit der Position aus dem neuesten Beleg
 * ({@link OffeneArtikelnummernRepositoryErweiterung}).
 *
 * @param externeArtikelnummer Nummer wie auf dem neuesten Beleg, getrimmt
 * @param anzahlBelege         Anzahl der Belege, die diese Nummer führen
 */
public record OffeneArtikelnummerZeile(String externeArtikelnummer, String bezeichnung, BigDecimal einzelpreis,
        String preiseinheit, String mengeneinheit, String abmessung, String werkstoff, String belegnummer,
        LocalDate belegDatum, Long dokumentId, long anzahlBelege) {
}
