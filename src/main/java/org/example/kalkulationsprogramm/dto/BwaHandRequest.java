package org.example.kalkulationsprogramm.dto;

/** Leere BWA zum Eintippen; {@code monat = null} heißt Jahreswerte. */
public record BwaHandRequest(Integer jahr, Integer monat) {
}
