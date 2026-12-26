package org.example.kalkulationsprogramm.dto.abwesenheit;

/** Warum für einen Benutzer nicht automatisch geantwortet werden kann. */
public enum PostfachHinweis {
    /** Dem Benutzer ist kein Postfach zugeordnet. */
    KEIN_POSTFACH,
    /** Sein Postfach ist ausgeschaltet, läuft aus oder verschickt nur Rechnungen. */
    ANTWORTET_NICHT
}
