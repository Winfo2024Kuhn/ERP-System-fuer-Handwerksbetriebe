package org.example.kalkulationsprogramm.service.lohn;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.springframework.web.multipart.MultipartFile;

/**
 * Gemeinsame Prüfung der Eingaben für Lohnabrechnungen – Nachtragen, Bearbeiten und KI-Vorschlag
 * nutzen dieselben Regeln und Meldungen.
 *
 * <ul>
 *   <li>Bruttolohn: größer 0, höchstens 1.000.000, höchstens zwei Nachkommastellen.</li>
 *   <li>PDF: höchstens {@value #MAX_MB} MB (Sammel-PDF aller Mitarbeiter), am Inhalt als PDF erkannt und
 *       mit PDFBox lesbar, ohne Passwort. Mit Seitenangabe ({@link PdfSeitenAuswahl#lies}) entsteht eine
 *       neue PDF aus genau diesen Seiten; der Rest wird nie gespeichert. Auch Laufzeitfehler aus PDFBox
 *       (kaputter Seitenbaum o. Ä.) geben 400 statt 500.</li>
 *   <li>PDF für eine Person ({@link #pdfFuerPerson}): Ab zwei Seiten sind die Seiten Pflicht, damit nie
 *       versehentlich eine ganze Sammel-PDF mit den Löhnen aller bei einer Person landet.</li>
 *   <li>Sammel-Ablage: {@link #oeffne} hält die PDF einmal offen, {@link OffenePdf#seiten} schneidet
 *       daraus beliebig oft.</li>
 * </ul>
 */
final class LohnabrechnungEingaben {

    static final int MAX_MB = 20;
    static final long MAX_DATEIGROESSE = MAX_MB * 1024L * 1024L;
    static final BigDecimal MAX_BRUTTO = new BigDecimal("1000000");
    /** Länge der Spalte {@code original_dateiname}. */
    static final int MAX_NAME = 255;
    private static final String PDF_ENDUNG = ".pdf";

    static final String KEINE_PDF = "Bitte eine PDF-Datei auswählen.";
    static final String ZU_GROSS = "Die Datei ist zu groß (höchstens " + MAX_MB + " MB).";
    static final String PASSWORT =
            "Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.";

    /**
     * Geprüfte PDF.
     *
     * @param inhalt       was abgelegt bzw. an die KI geschickt wird (ggf. nur die gewählten Seiten)
     * @param anzeigeName  bereinigter Dateiname des Browsers, nur zur Anzeige, höchstens {@value #MAX_NAME} Zeichen
     * @param seitenGesamt Seitenzahl der hochgeladenen PDF (vor dem Zuschneiden)
     */
    @SuppressWarnings("java:S6218") // equals/hashCode über das Array braucht keiner
    record LohnPdf(byte[] inhalt, String anzeigeName, int seitenGesamt) {
    }

    private LohnabrechnungEingaben() {
    }

    /** Größer 0, höchstens 1.000.000 und höchstens zwei Nachkommastellen (Spalte numeric(10,2)). */
    static BigDecimal gueltigerBrutto(BigDecimal bruttolohn) {
        if (bruttolohn == null || bruttolohn.signum() <= 0) {
            throw new UngueltigeEingabeException("Bitte einen Bruttolohn größer als 0 eintragen.");
        }
        if (bruttolohn.stripTrailingZeros().scale() > 2) {
            throw new UngueltigeEingabeException("Bitte den Bruttolohn mit höchstens zwei Nachkommastellen eintragen.");
        }
        if (bruttolohn.compareTo(MAX_BRUTTO) > 0) {
            throw new UngueltigeEingabeException("Der Bruttolohn ist zu hoch. Bitte den Betrag prüfen.");
        }
        return bruttolohn.setScale(2, RoundingMode.UNNECESSARY);
    }

    /**
     * Prüft die hochgeladene PDF und schneidet sie auf die angegebenen Seiten zu.
     *
     * @param seiten optionale Seitenangabe wie {@code "1,3-4"}; leer = ganze PDF unverändert
     * @return {@code null} ohne Datei (dann wird auch {@code seiten} ignoriert)
     */
    static LohnPdf pdfAus(MultipartFile datei, String seiten) {
        if (datei == null || datei.isEmpty()) {
            return null;
        }
        try (OffenePdf pdf = oeffne(datei)) {
            List<Integer> auswahl = PdfSeitenAuswahl.lies(seiten, pdf.seitenGesamt());
            byte[] abgelegt = auswahl.isEmpty() ? pdf.inhalt() : pdf.seiten(auswahl);
            return new LohnPdf(abgelegt, pdf.anzeigeName(), pdf.seitenGesamt());
        }
    }

    /**
     * Wie {@link #pdfAus}, für die Abrechnung genau einer Person: Hat die PDF mehr als eine Seite, muss
     * {@code seiten} angegeben sein.
     *
     * @param personName „Max Mustermann“ für die Meldung
     */
    static LohnPdf pdfFuerPerson(MultipartFile datei, String seiten, String personName) {
        LohnPdf pdf = pdfAus(datei, seiten);
        if (pdf != null && pdf.seitenGesamt() > 1 && (seiten == null || seiten.isBlank())) {
            throw new UngueltigeEingabeException("Die PDF hat " + pdf.seitenGesamt()
                    + " Seiten. Bitte die Seiten für " + personName + " angeben.");
        }
        return pdf;
    }

    /**
     * Prüft die PDF und hält sie zum mehrfachen Zuschneiden offen (im try-with-resources schließen).
     *
     * @throws UngueltigeEingabeException ohne Datei, zu groß, kein PDF-Inhalt, unlesbar oder mit Passwort
     */
    static OffenePdf oeffne(MultipartFile datei) {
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
        if (!LohnabrechnungDateiablage.istPdf(inhalt)) {
            throw new UngueltigeEingabeException(KEINE_PDF);
        }
        String anzeigeName = gekuerzterName(LohnabrechnungDateiablage.bereinigterName(datei.getOriginalFilename()));
        PDDocument dokument = null;
        try {
            // Große Sammel-PDFs nicht im Heap puffern (BACKEND_ARCH: PDFs mit Temp-Datei-Cache laden).
            dokument = Loader.loadPDF(inhalt, "", null, null, IOUtils.createTempFileOnlyStreamCache());
            return new OffenePdf(dokument, inhalt, anzeigeName, dokument.getNumberOfPages());
        } catch (InvalidPasswordException e) {
            throw new UngueltigeEingabeException(PASSWORT);
        } catch (IOException | RuntimeException e) {
            schliesse(dokument);
            throw new UngueltigeEingabeException(KEINE_PDF);
        }
    }

    /**
     * Eine geprüfte, geöffnete PDF.
     *
     * @param inhalt      die hochgeladenen Bytes, unverändert
     * @param anzeigeName bereinigter, gekürzter Dateiname des Browsers
     */
    @SuppressWarnings("java:S6218") // equals/hashCode über das Array braucht keiner
    record OffenePdf(PDDocument dokument, byte[] inhalt, String anzeigeName, int seitenGesamt)
            implements AutoCloseable {

        /** Neue PDF aus diesen (geprüften, 1-basierten) Seiten. Kaputte Seiten geben 400. */
        byte[] seiten(List<Integer> auswahl) {
            try {
                return PdfSeitenAuswahl.schneide(dokument, auswahl);
            } catch (IOException | RuntimeException e) {
                throw new UngueltigeEingabeException(KEINE_PDF);
            }
        }

        @Override
        public void close() {
            schliesse(dokument);
        }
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

    /** Kürzt auf die Spaltenlänge; eine Endung {@code .pdf} (gleich welche Schreibweise) bleibt erhalten. */
    static String gekuerzterName(String name) {
        if (name == null || name.length() <= MAX_NAME) {
            return name;
        }
        int endungStart = name.length() - PDF_ENDUNG.length();
        if (name.regionMatches(true, endungStart, PDF_ENDUNG, 0, PDF_ENDUNG.length())) {
            return name.substring(0, MAX_NAME - PDF_ENDUNG.length()) + name.substring(endungStart);
        }
        return name.substring(0, MAX_NAME);
    }
}
