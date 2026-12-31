package org.example.kalkulationsprogramm.service.lohn;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.pdf.HochgeladenePdf;
import org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl;
import org.springframework.web.multipart.MultipartFile;

/**
 * Gemeinsame Prüfung der Eingaben für Lohnabrechnungen – Nachtragen, Bearbeiten und KI-Vorschlag
 * nutzen dieselben Regeln und Meldungen.
 *
 * <ul>
 *   <li>Bruttolohn: größer 0, höchstens 1.000.000, höchstens zwei Nachkommastellen.</li>
 *   <li>PDF: geprüft über {@link HochgeladenePdf} (höchstens 20 MB für die Sammel-PDF aller Mitarbeiter,
 *       am Inhalt als PDF erkannt, mit PDFBox lesbar, ohne Passwort). Mit Seitenangabe ({@link PdfSeitenAuswahl#lies}) entsteht eine
 *       neue PDF aus genau diesen Seiten; der Rest wird nie gespeichert. Auch Laufzeitfehler aus PDFBox
 *       (kaputter Seitenbaum o. Ä.) geben 400 statt 500.</li>
 *   <li>PDF für eine Person ({@link #pdfFuerPerson}): Ab zwei Seiten sind die Seiten Pflicht, damit nie
 *       versehentlich eine ganze Sammel-PDF mit den Löhnen aller bei einer Person landet.</li>
 *   <li>Sammel-Ablage: {@link #oeffne} hält die PDF einmal offen, {@link OffenePdf#seiten} schneidet
 *       daraus beliebig oft.</li>
 * </ul>
 */
final class LohnabrechnungEingaben {

    static final BigDecimal MAX_BRUTTO = new BigDecimal("1000000");

    static final String KEINE_PDF = HochgeladenePdf.KEINE_PDF;

    /**
     * Geprüfte PDF.
     *
     * @param inhalt       was abgelegt bzw. an die KI geschickt wird (ggf. nur die gewählten Seiten)
     * @param anzeigeName  bereinigter Dateiname des Browsers, nur zur Anzeige, höchstens 255 Zeichen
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
        HochgeladenePdf.Offen pdf = HochgeladenePdf.oeffne(datei);
        return new OffenePdf(pdf.dokument(), pdf.inhalt(), pdf.anzeigeName(), pdf.seitenGesamt());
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
            try {
                dokument.close();
            } catch (IOException e) {
                // Nur gelesen, nichts zu retten; die Temp-Dateien räumt PDFBox selbst auf.
            }
        }
    }
}
