package org.example.kalkulationsprogramm.dto.Verrechnungslohn;

/**
 * Übernehmen des Stundensatzes eines Jahres auf alle Arbeitsgänge. Den Satz rechnet der Server
 * selbst mit den gespeicherten Einstellungen – der Client schickt nur das Jahr (und auf Wunsch
 * {@code nurErhoehen}).
 */
public record VerrechnungslohnUebernehmenRequest(Integer jahr, Boolean nurErhoehen) {

    /** Fachregel 13: nur fehlende und zu niedrige Sätze schreiben; fehlt das Feld, alle. */
    public boolean nurErhoehungen() {
        return Boolean.TRUE.equals(nurErhoehen);
    }
}
