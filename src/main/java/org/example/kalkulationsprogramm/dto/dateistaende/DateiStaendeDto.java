package org.example.kalkulationsprogramm.dto.dateistaende;

import java.util.List;

import org.example.kalkulationsprogramm.domain.DateiStaendeFehler;

/**
 * Frühere Stände einer Planungsdatei, neueste zuerst (Vertrag: {@code docs/datei-staende-api.md}).
 *
 * @param dateigroesse      Größe der Datei im Datei-Ordner, {@code null}, wenn sie dort fehlt
 * @param zusatzSpeicherMax was alle Stände bei dieser Größe zusammen brauchen, {@code null} ohne Datei
 * @param letzterFehler     warum die letzte Änderung nicht gesichert ist, {@code null}, wenn alles in Ordnung ist
 */
public record DateiStaendeDto(boolean aktiv, int maxStaende, Long dateigroesse, Long zusatzSpeicherMax,
        long belegterSpeicher, List<DateiStandDto> staende, DateiStaendeFehler letzterFehler) {
}
