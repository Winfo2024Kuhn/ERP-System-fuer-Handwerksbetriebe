package org.example.kalkulationsprogramm.service.beleg;

/** Was beim Speichern mit einem Beleg samt Lieferant passiert ist (Feld {@code uebernahme} der PUT-Antwort). */
public enum BelegUebernahme {
    /** Steht in der Kette und als offene Rechnung/Gutschrift in den Offenen Posten. */
    OFFENE_POSTEN,
    /** Steht in der Kette, nichts ist offen. */
    BESTELLUNGEN,
    /** Dieselbe Nummer gibt es bei diesem Lieferanten schon; es wurde nichts Zweites angelegt. */
    SCHON_VORHANDEN,
    /** Die Rechnung ist genehmigt oder bezahlt; die Korrektur am Beleg kam dort nicht an. */
    UNVERAENDERT
}
