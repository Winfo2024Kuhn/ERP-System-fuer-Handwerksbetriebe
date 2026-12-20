package org.example.kalkulationsprogramm.dto.Lieferant;

/** Eingabe für {@code POST /api/lieferanten/{id}/offene-artikelnummern/zuordnen}. */
public record ArtikelnummerZuordnenRequest(String externeArtikelnummer, Long artikelId) {
}
