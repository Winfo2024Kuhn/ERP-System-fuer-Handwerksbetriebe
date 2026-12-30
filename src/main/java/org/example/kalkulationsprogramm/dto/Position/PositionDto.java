package org.example.kalkulationsprogramm.dto.Position;

/** @param anzahlMitarbeiter alle mit dieser Position, auch ausgeschiedene */
public record PositionDto(Long id, String name, String beschreibung, long anzahlMitarbeiter) {
}
