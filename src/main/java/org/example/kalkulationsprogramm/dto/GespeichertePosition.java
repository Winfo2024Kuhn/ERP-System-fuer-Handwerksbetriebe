package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.PositionsArt;

/**
 * Schlanke Zeile aus {@code lieferant_dokument_position} für den Vergleich von Belegen – ohne Preise,
 * Projekt und Bezüge.
 *
 * @param id                   ID der Position; nach erneutem Auslesen gibt es sie nicht mehr
 * @param geschaeftsdokumentId ID der Geschäftsdaten (= ID des Dokuments)
 */
public record GespeichertePosition(Long id, Long geschaeftsdokumentId, PositionsArt positionsArt,
        String externeArtikelnummer, String bezeichnung, BigDecimal menge, String mengeneinheit, String werkstoff, String charge,
        String abmessung) {

    public AusgelesenePosition alsAusgelesen() {
        return new AusgelesenePosition(positionsArt, externeArtikelnummer, bezeichnung, menge, mengeneinheit, null,
                null, null, werkstoff, charge, abmessung);
    }
}
