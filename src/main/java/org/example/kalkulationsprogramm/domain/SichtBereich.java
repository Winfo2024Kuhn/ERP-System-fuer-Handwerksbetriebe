package org.example.kalkulationsprogramm.domain;

/**
 * Bereiche, für die ein Admin festlegt, wer sie sieht („Alle“ oder „nur diese Abteilungen“, Tabelle
 * {@code sichtregel}). Geprüft wird nur über {@code service/sichtregel/SichtRegeln}.
 *
 * <p>Ein neuer Bereich (z. B. für Issue #497 „Wer darf welche Mitarbeiterdaten sehen“) ist nur ein neuer
 * Wert hier – ohne Migration gilt bis zum ersten Speichern {@link #isStandardFuerAlle()}. Werte nie
 * umbenennen: Der Name steht in der Datenbank.
 */
public enum SichtBereich {

    KALENDER_URLAUB(true),
    /** Gesundheitsdaten (DSGVO Art. 9): ohne gespeicherte Regel sieht es niemand außer Admin, GF und man selbst. */
    KALENDER_KRANKHEIT(false),
    KALENDER_FORTBILDUNG_ZEITAUSGLEICH(true),
    KALENDER_GEBURTSTAG_MITARBEITER(true),
    KALENDER_GEBURTSTAG_KONTAKTE(true);

    private final boolean standardFuerAlle;

    SichtBereich(boolean standardFuerAlle) {
        this.standardFuerAlle = standardFuerAlle;
    }

    /** Gilt, solange für den Bereich noch keine Regel gespeichert ist: {@code true} = alle sehen ihn. */
    public boolean isStandardFuerAlle() {
        return standardFuerAlle;
    }
}
