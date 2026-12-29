package org.example.kalkulationsprogramm.service.textbezug;

/** Was die Suche im PDF-Text einer Rechnung ergeben hat ({@link RechnungTextbezug#pruefeRechnung}). */
enum Pruefung {
    /** Mindestens ein Beleg ist neu verknüpft. */
    ZUGEORDNET,
    /** PDF gelesen (auch ein Scan ohne Text), aber keine passende Nummer gefunden. */
    OFFEN,
    /** Keine E-Rechnung mit PDF oder kein Beleg, nach dem es sich zu suchen lohnt; das PDF blieb zu. */
    NICHTS_ZU_SUCHEN,
    /** Das PDF liegt nicht im Upload-Ordner. */
    DATEI_FEHLT,
    /** Das PDF ist defekt, mit Passwort geschützt oder zu groß. */
    NICHT_LESBAR
}
