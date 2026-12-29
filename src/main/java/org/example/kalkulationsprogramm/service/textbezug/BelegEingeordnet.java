package org.example.kalkulationsprogramm.service.textbezug;

/**
 * Ein Lieferanten-Dokument wurde mit seinen Vorgängern und Nachfolgern abgeglichen
 * ({@code DokumentAnalyseService.performRelink}) oder zeigt nach dem Zusammenführen von Doppeln ein neues
 * PDF ({@code DoppelZusammenfuehrung}). Danach sucht {@link TextbezugListener} im PDF-Text
 * weiter. Nur die ID, damit niemand mit einem veralteten Dokument arbeitet.
 */
public record BelegEingeordnet(Long dokumentId) {
}
