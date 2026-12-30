package org.example.kalkulationsprogramm.domain;

/** Wie das Büro einen Mangel aus der Wareneingangskontrolle erledigt hat. */
public enum KlaerungErgebnis {
    NACHGELIEFERT("nachgeliefert"),
    GUTSCHRIFT("Gutschrift vom Lieferanten"),
    SO_BEHALTEN("so behalten");

    private final String text;

    KlaerungErgebnis(String text) {
        this.text = text;
    }

    /** Für den Satz im Verlauf. */
    public String text() {
        return text;
    }
}
