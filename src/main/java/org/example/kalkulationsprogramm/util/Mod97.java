package org.example.kalkulationsprogramm.util;

/**
 * Rest nach ISO/IEC 7064 Mod 97-10 – gemeinsam für IBAN ({@link IbanPruefung}) und Leitweg-ID
 * ({@code util/kunde/KundenSteuerAngaben}). Rein, ohne Spring.
 *
 * <p>Buchstaben {@code A–Z} zählen als zweistellige Zahlen 10–35, Ziffern als sie selbst; gerechnet
 * wird Zeichen für Zeichen (keine große Zahl nötig). Erwartet nur Großbuchstaben und Ziffern – die
 * Aufrufer prüfen das Format vorher.
 */
public final class Mod97 {

    private Mod97() {
    }

    /** Rest der Zeichenkette (Buchstaben als 10–35) geteilt durch 97. */
    public static int rest(CharSequence zeichen) {
        int rest = 0;
        for (int i = 0; i < zeichen.length(); i++) {
            char c = zeichen.charAt(i);
            if (c >= '0' && c <= '9') {
                rest = (rest * 10 + (c - '0')) % 97;
            } else {
                rest = (rest * 100 + (c - 'A' + 10)) % 97;
            }
        }
        return rest;
    }
}
