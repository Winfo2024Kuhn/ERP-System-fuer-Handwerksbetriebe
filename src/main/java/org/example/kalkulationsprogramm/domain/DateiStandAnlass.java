package org.example.kalkulationsprogramm.domain;

/** Warum ein Stand einer Planungsdatei aufgehoben wurde. */
public enum DateiStandAnlass {
    /** Erster Stand beim Einschalten. */
    EINGESCHALTET,
    /** Die Datei wurde im Datei-Ordner geändert. */
    GEAENDERT,
    /** Inhalt, der beim Wiederherstellen ersetzt wurde. */
    VOR_WIEDERHERSTELLEN,
    /** Zurückgeholter Inhalt. */
    WIEDERHERGESTELLT
}
