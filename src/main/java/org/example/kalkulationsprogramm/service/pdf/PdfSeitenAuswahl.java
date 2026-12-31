package org.example.kalkulationsprogramm.service.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/**
 * Seitenangaben für Sammel-PDFs (Lohnabrechnungen aller Mitarbeiter in einer Datei vom
 * Steuerberater, mehrere Werkstoffzeugnisse in einer PDF): Text wie {@code "1,3-4"} lesen, gegen die Seitenzahl prüfen und genau diese Seiten
 * als neue PDF ausschneiden. Rein, ohne Spring und Datenbank.
 *
 * <ul>
 *   <li>{@link #lies}: streng, für Eingaben aus der Oberfläche. Format {@code 1}, {@code 1-2},
 *       {@code 1,3}, {@code 1,3-4} (Leerzeichen erlaubt, höchstens {@value #MAX_LAENGE} Zeichen),
 *       Fehler als {@link UngueltigeEingabeException} mit Meldung für den Nutzer.</li>
 *   <li>{@link #liesTolerant}: für KI-Antworten der Steuerberater-Ablage. Nur {@code 3} oder
 *       {@code 1-2}; alles andere heißt „ganze PDF“, zu große Nummern werden auf die PDF begrenzt.</li>
 * </ul>
 * Seiten sind 1-basiert, das Ergebnis aufsteigend und ohne Dubletten.
 */
public final class PdfSeitenAuswahl {

    /** Längste erlaubte Seitenangabe aus der Oberfläche. */
    public static final int MAX_LAENGE = 50;

    static final String FORMAT_FALSCH = "Bitte die Seiten so angeben: 1 oder 1-2 oder 1,3.";

    private static final Pattern LEERRAUM = Pattern.compile("\\s++");
    /** Liste aus Seiten oder Bereichen, ohne Leerraum; possessiv, damit nichts zurückverfolgt wird (ReDoS). */
    private static final Pattern LISTE = Pattern.compile("\\d{1,4}+(?:-\\d{1,4}+)?+(?:,\\d{1,4}+(?:-\\d{1,4}+)?+)*+");
    /** "3" oder "1-2" (wie bisher in der Steuerberater-Ablage), höchstens neunstellig gegen Überlauf. */
    private static final Pattern TOLERANT = Pattern.compile("(\\d{1,9}+)\\s*+(?:-\\s*+(\\d{1,9}+))?+");

    private PdfSeitenAuswahl() {
    }

    /**
     * Liest eine Seitenangabe aus der Oberfläche.
     *
     * @return die Seiten aufsteigend; leer bei fehlender Angabe (= ganze PDF)
     * @throws UngueltigeEingabeException bei falschem Format oder Seiten, die es nicht gibt
     */
    public static List<Integer> lies(String text, int seitenGesamt) {
        return lies(text, seitenGesamt, MAX_LAENGE);
    }

    /** Wie {@link #lies(String, int)}, mit eigener Grenze für lange Aufzählungen. */
    public static List<Integer> lies(String text, int seitenGesamt, int maxLaenge) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        if (text.length() > maxLaenge) {
            throw new UngueltigeEingabeException(FORMAT_FALSCH);
        }
        String ohneLeerraum = LEERRAUM.matcher(text).replaceAll("");
        if (!LISTE.matcher(ohneLeerraum).matches()) {
            throw new UngueltigeEingabeException(FORMAT_FALSCH);
        }
        List<int[]> bereiche = new ArrayList<>();
        for (String teil : ohneLeerraum.split(",")) {
            int strich = teil.indexOf('-');
            int von = Integer.parseInt(strich < 0 ? teil : teil.substring(0, strich));
            int bis = strich < 0 ? von : Integer.parseInt(teil.substring(strich + 1));
            if (von > bis) {
                throw new UngueltigeEingabeException(FORMAT_FALSCH);
            }
            bereiche.add(new int[] {von, bis});
        }
        // Erst prüfen, dann ausrollen: So entsteht nie eine Liste über die Seitenzahl hinaus.
        for (int[] bereich : bereiche) {
            pruefeSeite(bereich[0], seitenGesamt);
            pruefeSeite(bereich[1], seitenGesamt);
        }
        TreeSet<Integer> seiten = new TreeSet<>();
        for (int[] bereich : bereiche) {
            for (int seite = bereich[0]; seite <= bereich[1]; seite++) {
                seiten.add(seite);
            }
        }
        return List.copyOf(seiten);
    }

    /**
     * Liest eine Seitenangabe aus einer KI-Antwort: {@code "3"} oder {@code "1-2"}. Unbrauchbares
     * heißt ganze PDF; Nummern außerhalb werden auf die PDF begrenzt.
     *
     * @return die Seiten aufsteigend; leer nur bei einer PDF ohne Seiten
     */
    public static List<Integer> liesTolerant(String text, int seitenGesamt) {
        if (seitenGesamt < 1) {
            return List.of();
        }
        long von = 1;
        long bis = seitenGesamt;
        if (text != null && !text.isBlank()) {
            Matcher m = TOLERANT.matcher(text.trim());
            if (m.matches()) {
                von = Long.parseLong(m.group(1));
                bis = m.group(2) != null ? Long.parseLong(m.group(2)) : von;
            }
        }
        von = Math.max(1, Math.min(von, seitenGesamt));
        bis = Math.max(von, Math.min(bis, seitenGesamt));
        List<Integer> seiten = new ArrayList<>();
        for (long seite = von; seite <= bis; seite++) {
            seiten.add((int) seite);
        }
        return seiten;
    }

    /** Kurzform aufsteigender Seiten: {@code [1, 3, 4, 5]} → {@code "1,3-5"}. */
    public static String alsText(List<Integer> seiten) {
        StringBuilder text = new StringBuilder();
        int i = 0;
        while (i < seiten.size()) {
            int von = seiten.get(i);
            int bis = von;
            while (i + 1 < seiten.size() && seiten.get(i + 1) == bis + 1) {
                bis = seiten.get(++i);
            }
            if (!text.isEmpty()) {
                text.append(',');
            }
            text.append(von);
            if (bis > von) {
                text.append('-').append(bis);
            }
            i++;
        }
        return text.toString();
    }

    /**
     * Neue PDF aus den gewählten Seiten der geöffneten PDF (leer = alle Seiten). Die Seiten müssen
     * vorher geprüft sein ({@link #lies} oder {@link #liesTolerant}).
     */
    public static byte[] schneide(PDDocument original, List<Integer> seiten) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        schneide(original, seiten, out);
        return out.toByteArray();
    }

    /** Wie {@link #schneide(PDDocument, List)}, schreibt aber gleich weg, z. B. in eine Datei. */
    public static void schneide(PDDocument original, List<Integer> seiten, OutputStream ziel) throws IOException {
        try (PDDocument teil = new PDDocument()) {
            if (seiten.isEmpty()) {
                for (int i = 0; i < original.getNumberOfPages(); i++) {
                    teil.addPage(original.getPage(i));
                }
            } else {
                for (int seite : seiten) {
                    teil.addPage(original.getPage(seite - 1));
                }
            }
            teil.save(ziel);
        }
    }

    private static void pruefeSeite(int seite, int seitenGesamt) {
        if (seite < 1 || seite > seitenGesamt) {
            String gesamt = seitenGesamt == 1 ? "1 Seite" : seitenGesamt + " Seiten";
            throw new UngueltigeEingabeException(
                    "Seite " + seite + " gibt es in der PDF nicht. Sie hat " + gesamt + ".");
        }
    }
}
