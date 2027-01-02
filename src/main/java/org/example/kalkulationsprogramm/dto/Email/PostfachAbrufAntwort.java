package org.example.kalkulationsprogramm.dto.Email;

/**
 * Ergebnis von „E-Mails abrufen“ im Posteingang. Nennt weder Postfächer noch die Zahl neuer Mails, weil
 * nicht jeder alle Postfächer sehen darf.
 *
 * @param meldung fertiger Satz für die Oberfläche
 */
public record PostfachAbrufAntwort(Status status, String meldung) {

    public enum Status {
        /** Alle Postfächer wurden abgerufen. */
        FERTIG,
        /** Der Abruf dauert länger und läuft im Hintergrund weiter. */
        LAEUFT,
        /** Mindestens ein Postfach ließ sich nicht abrufen, die übrigen sind abgerufen. */
        FEHLER,
        /** Es ist kein Postfach eingerichtet. */
        KEIN_POSTFACH,
        /** Der Mail-Abruf ist in diesem System ausgeschaltet. */
        AUS
    }

    public static PostfachAbrufAntwort fertig() {
        return new PostfachAbrufAntwort(Status.FERTIG, "E-Mails abgerufen.");
    }

    public static PostfachAbrufAntwort laeuft() {
        return new PostfachAbrufAntwort(Status.LAEUFT,
                "Das Abrufen dauert etwas länger und läuft im Hintergrund weiter.");
    }

    public static PostfachAbrufAntwort fehler(int mitFehler, int postfaecher) {
        String wer = postfaecher == 1 ? "Das Postfach ließ"
                : mitFehler + " von " + postfaecher + " Postfächern " + (mitFehler == 1 ? "ließ" : "ließen");
        return new PostfachAbrufAntwort(Status.FEHLER,
                wer + " sich nicht abrufen. Ein Admin sieht den Grund unter Einstellungen → E-Mail.");
    }

    public static PostfachAbrufAntwort abgebrochen() {
        return new PostfachAbrufAntwort(Status.FEHLER,
                "Das Abrufen hat nicht geklappt. Bitte versuch es gleich noch einmal.");
    }

    public static PostfachAbrufAntwort keinPostfach() {
        return new PostfachAbrufAntwort(Status.KEIN_POSTFACH,
                "Es ist noch kein Postfach eingerichtet. Das macht ein Admin unter Einstellungen → E-Mail.");
    }

    public static PostfachAbrufAntwort aus() {
        return new PostfachAbrufAntwort(Status.AUS, "Das Abrufen von E-Mails ist in diesem System ausgeschaltet.");
    }
}
