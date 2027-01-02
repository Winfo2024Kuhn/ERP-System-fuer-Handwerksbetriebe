package org.example.kalkulationsprogramm.service.textbezug;

/**
 * Alle Belege eines Lieferanten wurden von Hand neu verknüpft ({@code BelegVerknuepfung.relinkDokumenteByLieferant},
 * {@code relinkAlleDokumente}). Danach sucht {@link TextbezugListener} im PDF-Text seiner E-Rechnungen
 * weiter. Ein Ereignis je Lieferant statt eines je Beleg.
 */
public record LieferantNeuVerknuepft(Long lieferantId) {
}
