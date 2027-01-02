package org.example.kalkulationsprogramm.dto.Benachrichtigung;

/** Was passiert, wenn der Benutzer einen Eintrag der Glocke wegklickt. */
public enum Wegklicken {
    /** Kommt nach 7 Tagen wieder, solange es offen ist. Ist es getan, verschwindet der Eintrag von selbst. */
    SPAETER,
    /** Bleibt weg: Das Programm merkt nicht sicher selbst, dass es getan ist, oder der Eintrag läuft vor der Erinnerung ab. */
    ERLEDIGT,
    /** Gelesen, bleibt weg. */
    GELESEN
}
