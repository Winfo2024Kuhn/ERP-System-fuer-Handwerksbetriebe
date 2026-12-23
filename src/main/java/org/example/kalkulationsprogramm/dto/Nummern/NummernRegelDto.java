package org.example.kalkulationsprogramm.dto.Nummern;

import java.util.List;

/**
 * Regel eines Nummernkreises, Antwort und Anfrage zugleich. Auswahlwerte kommen als Text, damit ein
 * ungültiger Wert eine verständliche Meldung statt eines JSON-Fehlers ergibt.
 *
 * @param naechsteNummer            {@code null} bei Zählung je Kunde oder STANDARD; in der Anfrage
 *                                  {@code null} = nicht ändern
 * @param folgedokumenteUebernehmen nur bei DOKUMENT, sonst {@code false}
 * @param dokumentPraefixe          nur bei DOKUMENT, sonst leer
 */
public record NummernRegelDto(String bereich, String format, String muster, String praefix, String suffix,
        String zaehltNeu, String zaehltJe, Integer ersteZahl, Long naechsteNummer, Boolean folgedokumenteUebernehmen,
        List<DokumentPraefixDto> dokumentPraefixe, Long version) {
}
