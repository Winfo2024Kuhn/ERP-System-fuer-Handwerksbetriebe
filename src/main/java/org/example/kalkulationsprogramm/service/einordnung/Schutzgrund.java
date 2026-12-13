package org.example.kalkulationsprogramm.service.einordnung;

/** Warum eine Mail geschützt ist (Beleg-Kürzel in {@link Einordnung#getBelege()}). */
public enum Schutzgrund {
    /** Von Hand einem Projekt, einer Anfrage oder einem Lieferanten zugeordnet. */
    ZUORDNUNG_VON_HAND,
    /** Wir haben auf die Mail geantwortet. */
    ANTWORT,
    /**
     * Der Absender wurde als Kunde, Lieferant, Steuerberater oder Ansprechpartner eingetragen: Die
     * Erkennung hatte die Mail fälschlich als Spam einsortiert.
     */
    BEKANNTER_KONTAKT
}
