package org.example.kalkulationsprogramm.service.einordnung;

/**
 * Bereinigt den Anzeigenamen des Absenders ({@code "Max Mustermann" <max@example.com>}) für die Spalte
 * {@code email.from_anzeigename}: Leerraum (auch Zeilenumbrüche und Tabs) wird zu einem Leerzeichen
 * zusammengefasst, übrige Steuer- und unsichtbare Formatzeichen fallen weg, der Rand entfernt und auf {@value #MAX_LAENGE} Zeichen gekürzt.
 * Der Name ist fremde Eingabe und wird nur als Text weitergegeben. Rein, ohne Spring.
 */
public final class AbsenderAnzeigename {

    /** Länge der Spalte {@code email.from_anzeigename}. */
    public static final int MAX_LAENGE = 200;

    private AbsenderAnzeigename() {
    }

    /** @return bereinigter Name oder {@code null}, wenn nichts Lesbares übrig bleibt */
    public static String bereinige(String roh) {
        if (roh == null) {
            return null;
        }
        StringBuilder name = new StringBuilder(Math.min(roh.length(), MAX_LAENGE));
        boolean leerraum = false;
        for (int i = 0; i < roh.length() && name.length() < MAX_LAENGE; i++) {
            char c = roh.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                leerraum = !name.isEmpty();
                continue;
            }
            if (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT) {
                continue;
            }
            if (leerraum) {
                name.append(' ');
                leerraum = false;
                if (name.length() >= MAX_LAENGE) {
                    break;
                }
            }
            name.append(c);
        }
        String ergebnis = name.toString().strip();
        return ergebnis.isEmpty() ? null : ergebnis;
    }
}
