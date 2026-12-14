package org.example.kalkulationsprogramm.service.terminkalender;

/**
 * Antwortfrist für Website-Anfragen: Termin an oder aus, Frist „von … bis …“ Werktage.
 * Der Termin steht am letzten Tag der Frist ({@code bisWerktage}).
 */
public record AnfrageFristEinstellung(boolean aktiv, int vonWerktage, int bisWerktage) {

    /** Für {@code {{ANTWORTFRIST}}}: „3–4 Werktage“, bei gleichen Werten „3 Werktage“, bei 1 „1 Werktag“. */
    public String text() {
        if (vonWerktage == bisWerktage) {
            return bisWerktage + (bisWerktage == 1 ? " Werktag" : " Werktage");
        }
        return vonWerktage + "–" + bisWerktage + " Werktage";
    }
}
