package org.example.kalkulationsprogramm.dto.Position;

/** Position anlegen oder ändern; geprüft wird im {@code PositionService}. */
public record PositionSpeichernDto(String name, String beschreibung) {
}
