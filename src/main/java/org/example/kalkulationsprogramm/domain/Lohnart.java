package org.example.kalkulationsprogramm.domain;

/**
 * Wie eine Person bezahlt wird (Spalte {@code mitarbeiter.lohnart}, V452). Den wirksamen
 * Monatslohn rechnet nur {@code service.lohn.MitarbeiterMonatslohn}.
 */
public enum Lohnart {
    /** Lohn je Stunde (Feld stundenlohn bzw. Stundenlohn-Historie). */
    STUNDENLOHN,
    /** Fester Betrag je Monat (Feld festerMonatslohn). */
    MONATSLOHN,
    /** Immer genau die Minijob-Grenze des Monats (Tabelle minijob_grenze), nur bei Minijob. */
    MINIJOB_GRENZE
}
