package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.util.Handelsvertreter;

/**
 * E-Mail-Adresse eines Lieferanten-Ansprechpartners mit seiner Aufgabe – nur die Spalten, die Mail-Zuordnung
 * und Endungs-Auswahl brauchen.
 */
public record LieferantAnsprechpartnerAdresse(Long lieferantId, String email, String aufgabe) {

    /** Handelsvertreter zählen nur mit der genauen Adresse, nie mit ihrer Domain ({@link Handelsvertreter}). */
    public boolean nurGenaueAdresse() {
        return Handelsvertreter.istVertreter(aufgabe);
    }
}
