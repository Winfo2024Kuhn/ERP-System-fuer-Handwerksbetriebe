package org.example.kalkulationsprogramm.util;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Die eine Schreibweise der Platzhalter für Briefvorlagen, Textbausteine und Mail-Vorlagen, gleich wie im Editor:
 * {@code {{SKONTO}}}, {@code {{skonto}}} und {@code {{ Skonto }}} sind dasselbe. Wer einen Platzhalter sucht, erkennt
 * damit genau die, die auch ersetzt werden. Alle Muster sind possessiv (kein ReDoS).
 */
public final class Platzhalter {

    /** Ein beliebiger Platzhalter; Gruppe 1 ist sein Name, wie er im Text steht. */
    public static final String REGEX = regex("([a-zA-Z0-9_äöüÄÖÜß]++)");

    private static final Pattern MUSTER = Pattern.compile(REGEX);

    private Platzhalter() {
    }

    /** Regulärer Ausdruck für genau diesen Namen (oder ein Teilmuster); Groß/klein stellt der Aufrufer ein. */
    public static String regex(String name) {
        return "\\{\\{\\s*+" + name + "\\s*+\\}\\}";
    }

    /** Name, unter dem der Wert hinterlegt ist. */
    public static String schluessel(String nameImText) {
        return nameImText.toUpperCase(Locale.ROOT);
    }

    /** Steht einer der Platzhalter im Text? */
    public static boolean enthaelt(String text, Set<String> namen) {
        if (text == null) {
            return false;
        }
        Matcher matcher = MUSTER.matcher(text);
        while (matcher.find()) {
            if (namen.contains(schluessel(matcher.group(1)))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Setzt alle Werte in einem Durchlauf ein; eingesetzte Werte werden nicht noch einmal durchsucht.
     *
     * @param werte je Name in Großbuchstaben; was hier fehlt, bleibt im Text stehen
     */
    public static String ersetze(String text, Map<String, String> werte) {
        return MUSTER.matcher(text).replaceAll(treffer -> Matcher.quoteReplacement(
                werte.getOrDefault(schluessel(treffer.group(1)), treffer.group())));
    }
}
