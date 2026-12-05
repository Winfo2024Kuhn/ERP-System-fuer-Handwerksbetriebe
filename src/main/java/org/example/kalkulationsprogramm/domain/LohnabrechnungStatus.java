package org.example.kalkulationsprogramm.domain;

/**
 * Status einer Lohnabrechnung im Importprozess.
 */
public enum LohnabrechnungStatus {
    /**
     * Lohnabrechnung wurde importiert, aber noch nicht von KI analysiert.
     */
    IMPORTIERT,

    /**
     * KI-Analyse läuft.
     */
    WIRD_ANALYSIERT,

    /**
     * KI-Analyse abgeschlossen, Daten extrahiert.
     */
    ANALYSIERT,

    /**
     * Fehler bei der Analyse.
     */
    FEHLER,

    /**
     * Von Hand nachgetragen (Bruttolohn eingetippt, PDF freiwillig), nicht aus einer E-Mail.
     */
    VON_HAND
}
