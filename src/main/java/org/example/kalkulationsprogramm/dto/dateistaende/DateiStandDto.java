package org.example.kalkulationsprogramm.dto.dateistaende;

import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.DateiStandAnlass;

/**
 * Ein aufgehobener Stand.
 *
 * @param gespeichertAm Änderungszeit der Datei in deutscher Ortszeit
 * @param aktuell       nur beim neuesten Stand, solange die Datei seither unverändert ist
 */
public record DateiStandDto(Long id, LocalDateTime gespeichertAm, long dateigroesse, boolean aktuell,
        DateiStandAnlass anlass) {
}
