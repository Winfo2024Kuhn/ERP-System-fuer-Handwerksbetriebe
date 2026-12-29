package org.example.kalkulationsprogramm.domain;

/** Warum die letzte Sicherung einer Planungsdatei im Hintergrund nicht ging. */
public enum DateiStaendeFehler {
    /** Auf dem Server ist zu wenig Platz frei. */
    KEIN_PLATZ,
    /** Die Datei ließ sich mehrmals hintereinander nicht lesen oder kopieren. */
    NICHT_LESBAR
}
