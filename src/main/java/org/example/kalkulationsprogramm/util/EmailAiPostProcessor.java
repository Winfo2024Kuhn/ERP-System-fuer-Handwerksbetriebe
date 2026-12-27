package org.example.kalkulationsprogramm.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Räumt Klartext-Antworten der KI auf: Codeblöcke, Markdown-Überschriften am Anfang, Anführungszeichen um den ganzen Text
 * und überzählige Leerzeilen. Absätze und Aufzählungen bleiben. Einleitung und Grußformel entfernt danach
 * {@code service.emailki.EmailKiAntwortRahmen}, der den Entwurf des Nutzers kennt.
 */
public final class EmailAiPostProcessor {

    private EmailAiPostProcessor() {}

    /** Der bereinigte Text; {@code null} bleibt {@code null}. */
    public static String sanitizePlainText(String input) {
        if (input == null) return null;
        String s = input.replace("\r\n", "\n").replace("\r", "\n").trim();
        if (s.isEmpty()) return "";

        // Entfernt umschließende Dreifach-Backticks (optional mit Sprache)
        s = stripCodeFences(s).trim();

        // Entfernt führende Markdown-Überschriften wie "# ..." oder "### ..."
        s = removeLeadingMarkdownHeadings(s).trim();

        // Entfernt paarige Anführungszeichen, wenn der gesamte Inhalt darin eingeschlossen ist
        s = unwrapSymmetricQuotes(s).trim();

        // Reduziert übermäßige Leerzeilen auf höchstens zwei
        return s.replaceAll("\n{3,}", "\n\n");
    }

    /** Entfernt führende und abschließende Markdown-Codeblöcke inklusive optionaler Sprache. */
    public static String stripCodeFences(String s) {
        // führender Codeblock
        s = s.replaceFirst("(?s)^\n*```[a-zA-Z0-9_-]*\n?", "");
        // abschließender Codeblock
        s = s.replaceFirst("(?s)\n?```\n*$", "");
        return s;
    }

    /** Filtert einleitende Markdown-Überschriften, sodass nur der eigentliche Inhalt bleibt. */
    static String removeLeadingMarkdownHeadings(String s) {
        String[] lines = s.split("\n", -1);
        int i = 0;
        while (i < lines.length) {
            String ln = lines[i].trim();
            if (ln.isEmpty()) { i++; continue; }
            if (ln.startsWith("#")) { i++; continue; }
            break;
        }
        return joinFrom(lines, i);
    }

    /** Schneidet paarige Anführungszeichen am Anfang und Ende des Textes ab. */
    static String unwrapSymmetricQuotes(String s) {
        if (s.length() >= 2) {
            char first = s.charAt(0);
            char last = s.charAt(s.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                // Prüft nicht weiter auf unpassende Anführungszeichen dazwischen; wird vorsichtig entfernt
                return s.substring(1, s.length() - 1).trim();
            }
        }
        return s;
    }

    /** Fügt ein Array von Zeilen ab einem Index wieder zu einem Text zusammen. */
    private static String joinFrom(String[] lines, int start) {
        if (start <= 0) return String.join("\n", lines);
        List<String> out = new ArrayList<>(lines.length - start);
        for (int i = start; i < lines.length; i++) {
            out.add(lines[i]);
        }
        return String.join("\n", out);
    }
}
