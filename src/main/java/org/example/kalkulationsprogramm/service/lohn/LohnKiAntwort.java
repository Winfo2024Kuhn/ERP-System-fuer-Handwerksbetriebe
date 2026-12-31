package org.example.kalkulationsprogramm.service.lohn;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.example.kalkulationsprogramm.util.HtmlKlartext;
import org.example.kalkulationsprogramm.util.KiGeldbetrag;

import tools.jackson.databind.JsonNode;

/**
 * Eine Abrechnung aus der Antwort der KI („Wo steht die Abrechnung von Max Mustermann und welcher
 * Bruttolohn steht darauf?“ bzw. ein Eintrag der Sammel-PDF), tolerant gelesen: Unplausible Werte
 * werden {@code null}, Text-Beträge wie „2.879,80“ werden gelesen. Die Seitenangabe ist noch ungeprüft (das macht {@link org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl}).
 *
 * @param gefunden steht die Person in der PDF?
 * @param name     Name wie in der PDF, ohne HTML, höchstens {@value #MAX_NAME} Zeichen
 * @param seiten   Seitenangabe der KI, roh
 */
record LohnKiAntwort(boolean gefunden, String name, String seiten, BigDecimal bruttolohn, Integer monat,
        Integer jahr) {

    static final int MAX_NAME = 100;

    /**
     * Regeln für die Felder einer Abrechnung – gleich für den Einzel- und den Sammel-Vorschlag, damit
     * beide Anweisungen dasselbe verlangen, was {@link #aus} liest.
     */
    static final String FELD_REGELN = """
            - seiten: 1-basierte Seiten genau dieser einen Abrechnung, z. B. "3" oder "3-4" oder "3,5".
            - bruttolohn: das Gesamtbrutto dieses Monats aus der Abrechnung, Punkt als Dezimaltrenner,
              ohne Tausenderpunkte.
            - monat und jahr: der Abrechnungsmonat, der auf der Abrechnung steht.
            - Fehlt ein Wert, null.
            """;

    /** Liest eine Abrechnung aus dem JSON der KI; {@code gefunden} fehlt beim Sammel-Vorschlag (dann false). */
    static LohnKiAntwort aus(JsonNode abrechnung) {
        return new LohnKiAntwort(
                abrechnung.path("gefunden").asBoolean(false),
                name(abrechnung.path("name").asString("")),
                abrechnung.path("seiten").asString(""),
                brutto(abrechnung),
                ganzzahl(abrechnung, "monat", 1, 12),
                ganzzahl(abrechnung, "jahr", 2000, 2100));
    }

    private static String name(String roh) {
        String ohneHtml = HtmlKlartext.zuText(roh).replaceAll("\\p{Cntrl}", " ").strip();
        if (ohneHtml.isEmpty()) {
            return null;
        }
        return ohneHtml.length() > MAX_NAME ? ohneHtml.substring(0, MAX_NAME).strip() : ohneHtml;
    }

    /** Größer 0 und höchstens so hoch, wie man ihn auch von Hand eintragen dürfte. */
    private static BigDecimal brutto(JsonNode root) {
        BigDecimal betrag = KiGeldbetrag.lese(root, "bruttolohn");
        if (betrag == null || betrag.signum() <= 0 || betrag.compareTo(LohnabrechnungEingaben.MAX_BRUTTO) > 0) {
            return null;
        }
        return betrag.setScale(2, RoundingMode.HALF_UP);
    }

    private static Integer ganzzahl(JsonNode root, String feld, int min, int max) {
        int wert = root.path(feld).asInt(0);
        return wert >= min && wert <= max ? wert : null;
    }
}
