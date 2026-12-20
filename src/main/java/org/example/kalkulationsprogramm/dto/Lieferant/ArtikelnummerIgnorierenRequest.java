package org.example.kalkulationsprogramm.dto.Lieferant;

/** Eingabe für {@code POST /api/lieferanten/{id}/offene-artikelnummern/ignorieren}. */
public record ArtikelnummerIgnorierenRequest(String externeArtikelnummer) {
}
