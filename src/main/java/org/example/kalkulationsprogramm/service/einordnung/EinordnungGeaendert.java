package org.example.kalkulationsprogramm.service.einordnung;

/**
 * Die Kategorie einer Mail hat gewechselt. Wird erst nach dem Commit der Transaktion
 * veröffentlicht und ist nur für Nachgelagertes ohne Pflicht gedacht. Pflichtfolgen (Urteil,
 * Sperre) schreibt der Kern in derselben Transaktion; der Server-Abgleich liest den Zustand per
 * Abfrage.
 *
 * @param nutzer angemeldeter Benutzer bei Handentscheidungen, sonst {@code null}
 */
public record EinordnungGeaendert(Long emailId, EinordnungKategorie alt, EinordnungKategorie neu,
        EinordnungQuelle quelle, String nutzer) {
}
