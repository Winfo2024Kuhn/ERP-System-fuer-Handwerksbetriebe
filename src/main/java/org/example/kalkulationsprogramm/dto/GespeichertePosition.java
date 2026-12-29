package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.PositionsArt;

/**
 * Schlanke Zeile aus {@code lieferant_dokument_position} für den Vergleich zweier Belege – ohne Preise,
 * Projekt und Bezüge.
 *
 * @param geschaeftsdokumentId ID der Geschäftsdaten (= ID des Dokuments)
 */
public record GespeichertePosition(Long geschaeftsdokumentId, PositionsArt positionsArt, String externeArtikelnummer,
        String bezeichnung, BigDecimal menge, String mengeneinheit, String werkstoff, String charge,
        String abmessung) {

    public AusgelesenePosition alsAusgelesen() {
        return new AusgelesenePosition(positionsArt, externeArtikelnummer, bezeichnung, menge, mengeneinheit, null,
                null, null, werkstoff, charge, abmessung);
    }
}
