package org.example.kalkulationsprogramm.domain;

/** Antwort auf die Frage, ob eine Auftragsbestätigung eine ältere ersetzt. */
public enum ErsetzungsEntscheidung {
    /** Nur noch die neue gilt. */
    NEUE_VERSION,
    /** Zwei echte Bestellungen; nicht wieder fragen. */
    BEIDE_GELTEN
}
