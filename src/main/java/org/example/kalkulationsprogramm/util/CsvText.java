package org.example.kalkulationsprogramm.util;

/** Freitext in CSV-Dateien (rein, ohne Spring): richtig eingefasst und in Excel nie eine Formel. */
public final class CsvText {

    private CsvText() {
    }

    /** Zelle in Anführungszeichen, einzeilig; {@code null} ergibt eine leere Zelle. Nicht für Zahlen, sie würden Text. */
    public static String zelle(String wert) {
        if (wert == null) {
            return "";
        }
        return '"' + ohneFormel(wert).replace("\"", "\"\"").replaceAll("[\\r\\n]", " ") + '"';
    }

    /**
     * Stellt einem Text, den Excel als Formel läse („=…“, „+…“, „-…“, „@…“), ein Hochkomma voran. Excel
     * übergeht führenden Leerraum: „ =1+1“ wäre sonst weiter eine Formel.
     */
    public static String ohneFormel(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String ohneLeerraum = text.stripLeading();
        char erstes = text.charAt(0);
        boolean formel = erstes == '\t' || erstes == '\r'
                || (!ohneLeerraum.isEmpty() && "=+-@".indexOf(ohneLeerraum.charAt(0)) >= 0);
        return formel ? "'" + text : text;
    }
}
