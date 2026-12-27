package org.example.kalkulationsprogramm.util;

import java.text.Normalizer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Bausteine zum Finden von Kontaktdaten in freiem Text, bevor er an eine KI geht. Gemeinsam genutzt von der Signatur-KI
 * ({@code SignaturKiMuster}) und der E-Mail-KI ({@code service.emailki.pseudonym}). Alle Wiederholungen sind possessiv.
 */
public final class KontaktMuster {

    public static final String LEER = "[\\s\\u00A0\\u2000-\\u200B\\u202F\\u205F\\u3000]";
    public static final Pattern LEERRAUM = Pattern.compile(LEER + "++");
    public static final String KEIN_WORT_DAVOR = "(?<![\\p{L}\\p{N}])";
    public static final String KEIN_WORT_DANACH = "(?![\\p{L}\\p{N}])";

    // Der Blick zurück ist nötig: Ohne ihn fängt die Suche in einem langen Wort an jedem Zeichen neu an.
    public static final String MAILADRESSE = "(?<![\\p{L}\\p{N}._%+-])[\\p{L}\\p{N}._%+-]++@[\\p{L}\\p{N}-]++(?:\\.[\\p{L}\\p{N}-]++)++";
    public static final String IBAN = KEIN_WORT_DAVOR + "[A-Z]{2}\\d{2}(?:" + LEER + "?+[0-9A-Z]{4}){3,7}+(?:" + LEER + "?+[0-9A-Z]{1,3})?+"
            + KEIN_WORT_DANACH;

    private KontaktMuster() {
    }

    /**
     * Kleinbuchstaben genau so, wie {@code CASE_INSENSITIVE | UNICODE_CASE} vergleicht: Zeichen für Zeichen, gleiche Länge. Auch
     * das türkische ı und İ werden zu i, sonst fände das Muster einen Wert, zu dem es keinen Schlüssel gibt.
     */
    public static String klein(String text) {
        StringBuilder klein = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            klein.append(Character.toLowerCase(Character.toUpperCase(text.charAt(i))));
        }
        return klein.toString();
    }

    /** „a“ mit eigenem Umlaut-Zeichen (so schreibt es macOS) wird zu „ä“. */
    public static String zusammengesetzt(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC);
    }

    /**
     * Regex für {@code wert}, gleich wie die Wörter getrennt sind; ss und ß, Umlaute und ihre Umschrift (ü und ue) sowie
     * alle Bindestriche gelten als gleich. Mit {@code CASE_INSENSITIVE | UNICODE_CASE} verwenden.
     */
    public static String tolerant(String wert) {
        return LEERRAUM.splitAsStream(wert).filter(w -> !w.isEmpty()).map(KontaktMuster::wort).collect(Collectors.joining(LEER + "*+"));
    }

    private static String wort(String wort) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < wort.length(); i++) {
            char c = wort.charAt(i);
            String paar = gleichwertig(wort, i);
            if (paar != null) {
                sb.append(paar);
                i += "ßẞäöüÄÖÜ".indexOf(c) >= 0 ? 0 : 1;
            } else if (c == '-' || c >= '\u2010' && c <= '\u2015') {
                sb.append("[\\u2010-\\u2015-]");
            } else if (Character.isLetterOrDigit(c) || Character.isSurrogate(c)) {
                sb.append(c);
            } else {
                sb.append('\\').append(c);
            }
        }
        return sb.toString();
    }

    /** Atomare Auswahl: ß und ẞ sind ohne Groß/Klein dasselbe Zeichen, sonst verdoppelte jedes ß die Suchwege. */
    private static String gleichwertig(String wort, int i) {
        char c = Character.toLowerCase(wort.charAt(i));
        if (c == 'ß' || wort.regionMatches(true, i, "ss", 0, 2)) {
            return "(?>ss|ß|ẞ)";
        }
        if (c == 'ä' || wort.regionMatches(true, i, "ae", 0, 2)) {
            return "(?>ae|ä)";
        }
        if (c == 'ö' || wort.regionMatches(true, i, "oe", 0, 2)) {
            return "(?>oe|ö)";
        }
        return c == 'ü' || wort.regionMatches(true, i, "ue", 0, 2) ? "(?>ue|ü)" : null;
    }
}
