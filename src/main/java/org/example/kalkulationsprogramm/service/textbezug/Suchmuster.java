package org.example.kalkulationsprogramm.service.textbezug;

import java.util.Locale;

/**
 * Eine Belegnummer, vorbereitet für den Vergleich mit einem Text: nur Buchstaben und Ziffern, dazu je
 * Stelle, ob davor ein Trennzeichen stehen darf oder muss. Rein, ohne Regex (linear).
 *
 * <p>Trennzeichen dürfen abweichen („AU-2026-1234“ = „AU 2026/1234“ = „AU20261234“). Zwischen Ziffern
 * aber nur, wo es die Nummer nicht verfälscht: nach einer Jahreszahl oder wenn danach noch mindestens
 * {@value #MIN_REST_ZIFFERN} Ziffern kommen. Beginnt die Nummer selbst mit der Jahreszahl und folgen wenige
 * Ziffern, muss das Trennzeichen sichtbar sein. Sonst wäre „AU-1234 5 Stück“ die Nummer „AU-1234/5“.
 */
final class Suchmuster {

    static final int MAX_NUMMER = 64;
    static final int MIN_REST_ZIFFERN = 4;
    /** So viele Trennzeichen hintereinander sind höchstens erlaubt („RL 12 - 987“). */
    private static final int MAX_TRENNER = 3;
    private static final String VERBINDER = "-_/.\u2010\u2011\u2012\u2013\u2014";

    private enum Trennung {
        /** Hier trennt die Nummer nicht, der Text darf es auch nicht. */
        KEINE,
        /** Mit, ohne oder mit anderem Trennzeichen. */
        FREI,
        /** Ein sichtbares Trennzeichen muss da sein. */
        SICHTBAR,
        /** Die Nummer trennt hier nur mit Leerzeichen; irgendein Trennzeichen muss da sein. */
        IRGENDEINE,
        /** Ohne Trennzeichen oder mit einem sichtbaren, nie nur ein Leerzeichen. */
        KEIN_LEERZEICHEN
    }

    private final String zeichen;
    private final Trennung[] davor;

    private Suchmuster(String zeichen, Trennung[] davor) {
        this.zeichen = zeichen;
        this.davor = davor;
    }

    /** @return {@code null}, wenn die Nummer leer oder länger als {@link #MAX_NUMMER} ist */
    static Suchmuster von(String nummer) {
        if (nummer == null || nummer.length() > MAX_NUMMER) {
            return null;
        }
        String roh = nummer.toLowerCase(Locale.ROOT);
        String zeichen = BelegnummerImText.normalisiert(nummer);
        if (zeichen.isEmpty()) {
            return null;
        }
        Trennung[] davor = new Trennung[zeichen.length()];
        davor[0] = Trennung.KEINE;
        int stelle = 0;
        int letzte = -1;
        for (int i = 0; i < roh.length(); i++) {
            if (!Character.isLetterOrDigit(roh.charAt(i))) {
                continue;
            }
            if (stelle > 0) {
                davor[stelle] = trennung(zeichen, stelle, roh.substring(letzte + 1, i));
            }
            letzte = i;
            stelle++;
        }
        return new Suchmuster(zeichen, davor);
    }

    private static Trennung trennung(String zeichen, int stelle, String trenner) {
        boolean ziffernVorher = Character.isDigit(zeichen.charAt(stelle - 1));
        boolean ziffernNachher = Character.isDigit(zeichen.charAt(stelle));
        if (!ziffernVorher) {
            return ziffernNachher || !trenner.isEmpty() ? Trennung.FREI : Trennung.KEINE;
        }
        if (ziffernNachher && stelle == 4 && nachJahreszahl(zeichen, stelle)
                && restZiffern(zeichen, stelle) < BelegnummerImText.MIN_ZIFFERN) {
            // „Zeitraum 2026 15 Tage“ ist nicht die Nummer „2026-15“
            return trenner.isEmpty() ? Trennung.KEIN_LEERZEICHEN : Trennung.SICHTBAR;
        }
        if (ziffernNachher && (nachJahreszahl(zeichen, stelle)
                || (!trenner.isEmpty() && restZiffern(zeichen, stelle) >= MIN_REST_ZIFFERN))) {
            return Trennung.FREI;
        }
        if (trenner.isEmpty()) {
            return Trennung.KEINE;
        }
        return trenner.isBlank() ? Trennung.IRGENDEINE : Trennung.SICHTBAR;
    }

    /** Endet direkt vor der Stelle eine alleinstehende Jahreszahl 20xx, „au2026|1234“? */
    private static boolean nachJahreszahl(String zeichen, int stelle) {
        return stelle >= 4 && zeichen.startsWith("20", stelle - 4)
                && Character.isDigit(zeichen.charAt(stelle - 2)) && Character.isDigit(zeichen.charAt(stelle - 1))
                && (stelle == 4 || !Character.isDigit(zeichen.charAt(stelle - 5)));
    }

    private static int restZiffern(String zeichen, int stelle) {
        int ende = stelle;
        while (ende < zeichen.length() && Character.isDigit(zeichen.charAt(ende))) {
            ende++;
        }
        return ende - stelle;
    }

    char erstesZeichen() {
        return zeichen.charAt(0);
    }

    /** Position hinter der Nummer, wenn sie im (kleingeschriebenen) Text ab {@code start} steht, sonst -1. */
    int ende(String text, int start) {
        int pos = start;
        for (int i = 0; i < zeichen.length(); i++) {
            if (i > 0) {
                int nachTrennern = hinterTrennern(text, pos);
                if (!erlaubt(davor[i], text, pos, nachTrennern)) {
                    return -1;
                }
                pos = nachTrennern;
            }
            if (pos >= text.length() || text.charAt(pos) != zeichen.charAt(i)) {
                return -1;
            }
            pos++;
        }
        return pos;
    }

    private static int hinterTrennern(String text, int pos) {
        int ende = pos;
        while (ende < text.length() && ende - pos < MAX_TRENNER
                && (istLeerzeichen(text.charAt(ende)) || istVerbinder(text.charAt(ende)))) {
            ende++;
        }
        return ende;
    }

    private static boolean erlaubt(Trennung trennung, String text, int von, int bis) {
        return switch (trennung) {
            case FREI -> true;
            case KEINE -> von == bis;
            case IRGENDEINE -> bis > von;
            case SICHTBAR -> sichtbar(text, von, bis);
            case KEIN_LEERZEICHEN -> von == bis || sichtbar(text, von, bis);
        };
    }

    private static boolean sichtbar(String text, int von, int bis) {
        return text.substring(von, bis).chars().anyMatch(c -> istVerbinder((char) c));
    }

    /** Leerzeichen innerhalb einer Zeile, nie ein Zeilenumbruch. */
    static boolean istLeerzeichen(char c) {
        return c == ' ' || c == '\t' || c == '\u00A0' || c == '\u202F';
    }

    /** Zeichen, die Teile einer Nummer verbinden. */
    static boolean istVerbinder(char c) {
        return VERBINDER.indexOf(c) >= 0;
    }
}
