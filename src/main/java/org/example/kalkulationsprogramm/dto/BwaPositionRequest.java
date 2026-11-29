package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;

/**
 * Kostenzeile anlegen oder ändern. {@code kostengruppe} als Text, damit ein unbekannter Wert eine
 * verständliche 400-Meldung bekommt statt eines JSON-Fehlers.
 */
public record BwaPositionRequest(String kontonummer, String bezeichnung, BigDecimal betragMonat,
                                 BigDecimal betragKumuliert, String kostengruppe) {
}
