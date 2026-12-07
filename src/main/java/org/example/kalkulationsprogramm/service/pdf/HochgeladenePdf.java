package org.example.kalkulationsprogramm.service.pdf;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.springframework.web.multipart.MultipartFile;

/**
 * Gemeinsame Prüfung hochgeladener PDFs – für Lohnabrechnungen ({@code LohnabrechnungEingaben}) und
 * BG-Beitragsbescheide. Höchstens {@value #MAX_MB} MB, am Inhalt als PDF erkannt (nicht an Endung oder
 * Content-Type), mit PDFBox lesbar, ohne Passwort. Jede Lese-Ausnahme von PDFBox ({@code IOException}
 * und {@code RuntimeException}) wird zu 400 statt 500. Der Dateiname des Browsers wird nur bereinigt als
 * Anzeigename benutzt, nie als Pfad.
 */
public final class HochgeladenePdf {

    public static final int MAX_MB = 20;
    public static final long MAX_DATEIGROESSE = MAX_MB * 1024L * 1024L;
    /** Länge der Spalten für Anzeigenamen. */
    public static final int MAX_NAME = 255;

    public static final String KEINE_PDF = "Bitte eine PDF-Datei auswählen.";
    public static final String ZU_GROSS = "Die Datei ist zu groß (höchstens " + MAX_MB + " MB).";
    public static final String PASSWORT =
            "Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.";

    private static final byte[] PDF_ANFANG = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final String PDF_ENDUNG = ".pdf";

    private HochgeladenePdf() {
    }

    /**
     * Geprüfte, wieder geschlossene PDF.
     *
     * @param inhalt       die hochgeladenen Bytes, unverändert
     * @param anzeigeName  bereinigter, gekürzter Dateiname des Browsers ({@code null} ohne Namen)
     * @param seitenGesamt Seitenzahl
     */
    @SuppressWarnings("java:S6218") // equals/hashCode über das Array braucht keiner
    public record Geprueft(byte[] inhalt, String anzeigeName, int seitenGesamt) {
    }

    /**
     * Geprüfte, geöffnete PDF (im try-with-resources schließen).
     *
     * @param inhalt      die hochgeladenen Bytes, unverändert
     * @param anzeigeName bereinigter, gekürzter Dateiname des Browsers
     */
    @SuppressWarnings("java:S6218")
    public record Offen(PDDocument dokument, byte[] inhalt, String anzeigeName, int seitenGesamt)
            implements AutoCloseable {

        @Override
        public void close() {
            schliesse(dokument);
        }
    }

    /**
     * Prüft die PDF und schließt sie gleich wieder.
     *
     * @throws UngueltigeEingabeException ohne Datei, zu groß, kein PDF-Inhalt, unlesbar oder mit Passwort
     */
    public static Geprueft pruefe(MultipartFile datei) {
        try (Offen pdf = oeffne(datei)) {
            return new Geprueft(pdf.inhalt(), pdf.anzeigeName(), pdf.seitenGesamt());
        }
    }

    /**
     * Prüft die PDF und hält sie offen (z. B. zum Zuschneiden).
     *
     * @throws UngueltigeEingabeException ohne Datei, zu groß, kein PDF-Inhalt, unlesbar oder mit Passwort
     */
    public static Offen oeffne(MultipartFile datei) {
        if (datei == null || datei.isEmpty()) {
            throw new UngueltigeEingabeException(KEINE_PDF);
        }
        if (datei.getSize() > MAX_DATEIGROESSE) {
            throw new UngueltigeEingabeException(ZU_GROSS);
        }
        byte[] inhalt;
        try {
            inhalt = datei.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Hochgeladene Datei nicht lesbar", e);
        }
        if (!istPdf(inhalt)) {
            throw new UngueltigeEingabeException(KEINE_PDF);
        }
        String anzeigeName = gekuerzterName(bereinigterName(datei.getOriginalFilename()));
        PDDocument dokument = null;
        try {
            // Große PDFs nicht im Heap puffern (BACKEND_ARCH: PDFs mit Temp-Datei-Cache laden).
            dokument = Loader.loadPDF(inhalt, "", null, null, IOUtils.createTempFileOnlyStreamCache());
            return new Offen(dokument, inhalt, anzeigeName, dokument.getNumberOfPages());
        } catch (InvalidPasswordException e) {
            throw new UngueltigeEingabeException(PASSWORT);
        } catch (IOException | RuntimeException e) {
            schliesse(dokument);
            throw new UngueltigeEingabeException(KEINE_PDF);
        }
    }

    /** Beginnt der Inhalt wie eine PDF ({@code %PDF-})? Prüft den Inhalt, nicht Endung oder Content-Type. */
    public static boolean istPdf(byte[] inhalt) {
        return inhalt != null && inhalt.length >= PDF_ANFANG.length
                && Arrays.equals(inhalt, 0, PDF_ANFANG.length, PDF_ANFANG, 0, PDF_ANFANG.length);
    }

    /**
     * Anzeigename aus dem Dateinamen des Browsers: ohne Pfad, ohne Steuerzeichen und ohne Zeichen, die in
     * Dateinamen verboten sind. Nur als Anzeige gespeichert, nie als Pfad benutzt.
     *
     * @return {@code null} bei leerem Namen
     */
    public static String bereinigterName(String original) {
        if (original == null || original.isBlank()) {
            return null;
        }
        String ohneSteuerzeichen = original.replaceAll("\\p{Cntrl}", "_").replace('\\', '/');
        Path dateiname = Path.of(ohneSteuerzeichen).getFileName();
        if (dateiname == null) {
            return null;
        }
        String name = dateiname.toString().replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return name.isEmpty() ? null : name;
    }

    /** Kürzt auf {@value #MAX_NAME} Zeichen; eine Endung {@code .pdf} (gleich welche Schreibweise) bleibt erhalten. */
    public static String gekuerzterName(String name) {
        if (name == null || name.length() <= MAX_NAME) {
            return name;
        }
        int endungStart = name.length() - PDF_ENDUNG.length();
        if (name.regionMatches(true, endungStart, PDF_ENDUNG, 0, PDF_ENDUNG.length())) {
            return name.substring(0, MAX_NAME - PDF_ENDUNG.length()) + name.substring(endungStart);
        }
        return name.substring(0, MAX_NAME);
    }

    private static void schliesse(PDDocument dokument) {
        if (dokument == null) {
            return;
        }
        try {
            dokument.close();
        } catch (IOException e) {
            // Nur gelesen, nichts zu retten; die Temp-Dateien räumt PDFBox selbst auf.
        }
    }
}
