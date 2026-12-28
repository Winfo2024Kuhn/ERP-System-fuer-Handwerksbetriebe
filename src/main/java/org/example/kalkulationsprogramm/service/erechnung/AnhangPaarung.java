package org.example.kalkulationsprogramm.service.erechnung;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.util.SicheresXml;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import lombok.extern.slf4j.Slf4j;

/**
 * Ordnet einer E-Rechnungs-XML die PDF zu, die dieselbe Rechnung zeigt – für Mails, in denen der
 * Lieferant beides mitschickt. Reine Klasse ohne Spring und Datenbank.
 *
 * <p>Reihenfolge:
 * <ol>
 * <li>Die Rechnungsnummer aus der XML steht im <b>Dateinamen</b> einer PDF.</li>
 * <li>Die Rechnungsnummer steht im <b>Text</b> genau einer PDF (nur die ersten
 * {@value #MAX_SEITEN} Seiten, nur PDFs bis {@value #MAX_PDF_BYTES} Bytes). Steht sie in
 * mehreren PDFs (Rechnung und Lieferschein), ist das nicht eindeutig – dann gibt es kein Paar.</li>
 * <li>Rückfall: genau eine PDF und genau eine XML.</li>
 * </ol>
 * Verglichen wird ohne Sonderzeichen und Groß-/Kleinschreibung („RE-2026-0814“ = „re 2026 0814“).
 */
@Slf4j
public final class AnhangPaarung {

    /** Mehr Seiten liest die Textsuche nicht – die Rechnungsnummer steht vorn. */
    static final int MAX_SEITEN = 3;

    /** Größere PDFs (Kataloge, Scans) werden für die Textsuche nicht geöffnet. */
    static final long MAX_PDF_BYTES = 15L * 1024 * 1024;

    /** Größere XML-Dateien sind keine Rechnung – sie werden nicht gelesen. */
    static final long MAX_XML_BYTES = 10L * 1024 * 1024;

    /** Kürzere Nummern stehen zufällig in jedem Text (Datum, Menge) – nur im Dateinamen gesucht. */
    static final int MIN_LAENGE_FUER_TEXTSUCHE = 4;

    private AnhangPaarung() {
    }

    /** Ein Anhang: Kennung, Dateiname wie in der Mail und Ort der Datei (darf fehlen). */
    public record Anhang(Long id, String dateiname, Path pfad) {

        public boolean istPdf() {
            return endetAuf(".pdf");
        }

        public boolean istXml() {
            return endetAuf(".xml");
        }

        private boolean endetAuf(String endung) {
            return dateiname != null && dateiname.toLowerCase(Locale.ROOT).endsWith(endung);
        }
    }

    /**
     * Die PDF zur XML – oder {@code null}, wenn es kein eindeutiges Paar gibt.
     *
     * @param freiePdfs PDFs derselben Mail, die noch zu keiner anderen XML gehören
     * @param xmlAnzahl Anzahl der XML-Anhänge in der Mail (für den Rückfall 1 PDF + 1 XML)
     */
    public static Anhang findePdf(Anhang xml, List<Anhang> freiePdfs, long xmlAnzahl) {
        if (freiePdfs.isEmpty()) {
            return null;
        }
        return findePdfZurNummer(rechnungsnummer(xml.pfad()), freiePdfs,
                freiePdfs.size() == 1 && xmlAnzahl == 1);
    }

    /**
     * Wie {@link #findePdf}, wenn die Rechnungsnummer schon bekannt ist (z. B. aus den
     * gespeicherten Geschäftsdaten).
     *
     * @param genauEinPaar die Mail enthält genau eine PDF und genau eine XML
     */
    public static Anhang findePdfZurNummer(String rechnungsnummer, List<Anhang> freiePdfs, boolean genauEinPaar) {
        if (freiePdfs.isEmpty()) {
            return null;
        }
        String gesucht = normalisiere(rechnungsnummer);
        if (!gesucht.isEmpty()) {
            for (Anhang pdf : freiePdfs) {
                if (normalisiere(pdf.dateiname()).contains(gesucht)) {
                    return pdf;
                }
            }
            Anhang imText = einzigePdfMitText(gesucht, freiePdfs);
            if (imText != null) {
                return imText;
            }
        }
        return genauEinPaar ? freiePdfs.get(0) : null;
    }

    private static Anhang einzigePdfMitText(String gesucht, List<Anhang> pdfs) {
        if (gesucht.length() < MIN_LAENGE_FUER_TEXTSUCHE) {
            return null;
        }
        List<Anhang> treffer = new ArrayList<>();
        for (Anhang pdf : pdfs) {
            if (normalisiere(textDerErstenSeiten(pdf.pfad())).contains(gesucht)) {
                treffer.add(pdf);
            }
        }
        return treffer.size() == 1 ? treffer.get(0) : null;
    }

    /**
     * Die Rechnungsnummer einer E-Rechnung: bei CII (XRechnung, ZUGFeRD) die {@code ID} in
     * {@code ExchangedDocument}, bei UBL die {@code ID} direkt unter {@code Invoice} bzw.
     * {@code CreditNote}. {@code null}, wenn die Datei fehlt, zu groß oder keine lesbare XML ist
     * (auch bei DOCTYPE – der Leser lehnt sie ab).
     */
    public static String rechnungsnummer(Path xml) {
        if (xml == null || !Files.isRegularFile(xml)) {
            return null;
        }
        try {
            if (Files.size(xml) > MAX_XML_BYTES) {
                return null;
            }
            return rechnungsnummer(SicheresXml.parse(Files.readAllBytes(xml)));
        } catch (IOException | RuntimeException e) {
            // Nur die Fehlerart: Pfad und Inhalt tragen Namen aus der Rechnung (DSGVO).
            log.debug("Rechnungsnummer nicht aus der XML lesbar: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * Wie {@link #rechnungsnummer(Path)}, aus dem schon gelesenen Inhalt der XML. Damit lesen
     * Paarung und Auslesen der Geschäftsdaten die Nummer an derselben Stelle – nicht die
     * Profil- oder Prozesskennung, die in einer CII-Rechnung als erste {@code ID} davor steht.
     */
    public static String rechnungsnummerAusInhalt(String xml) {
        if (xml == null || xml.isBlank() || xml.length() > MAX_XML_BYTES) {
            return null;
        }
        try {
            return rechnungsnummer(SicheresXml.parse(xml));
        } catch (RuntimeException e) {
            log.debug("Rechnungsnummer nicht aus der XML lesbar: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * Ist das statt einer Rechnungsnummer die Profilkennung einer CII-Rechnung ({@code urn:…})?
     * Früher wurde sie als Dokumentnummer gespeichert; sie zählt wie eine fehlende Nummer.
     */
    static boolean istProfilkennung(String nummer) {
        return nummer != null && nummer.toLowerCase(Locale.ROOT).startsWith("urn:");
    }

    private static String rechnungsnummer(Document dokument) {
        for (String kopf : List.of("ExchangedDocument", "HeaderExchangedDocument")) {
            for (Element element : SicheresXml.elemente(dokument, kopf)) {
                String nummer = SicheresXml.kinder(element).get("ID");
                if (nummer != null && !nummer.isBlank()) {
                    return nummer.trim();
                }
            }
        }
        String nummer = SicheresXml.kinder(dokument.getDocumentElement()).get("ID");
        return nummer == null || nummer.isBlank() ? null : nummer.trim();
    }

    /** Text der ersten Seiten – leer, wenn die Datei fehlt, zu groß oder keine lesbare PDF ist. */
    private static String textDerErstenSeiten(Path pdf) {
        if (pdf == null || !Files.isRegularFile(pdf)) {
            return "";
        }
        try {
            if (Files.size(pdf) > MAX_PDF_BYTES) {
                return "";
            }
            try (PDDocument dokument = Loader.loadPDF(pdf.toFile(), IOUtils.createTempFileOnlyStreamCache())) {
                PDFTextStripper leser = new PDFTextStripper();
                leser.setStartPage(1);
                leser.setEndPage(MAX_SEITEN);
                return leser.getText(dokument);
            }
        } catch (IOException | RuntimeException e) {
            log.debug("PDF-Text für die Paarung nicht lesbar: {}", e.getClass().getSimpleName());
            return "";
        }
    }

    /** Nur Buchstaben und Ziffern, klein – für den Vergleich von Nummern, Dateinamen und Text. */
    static String normalisiere(String wert) {
        if (wert == null) {
            return "";
        }
        StringBuilder ergebnis = new StringBuilder(wert.length());
        for (char zeichen : wert.toLowerCase(Locale.ROOT).toCharArray()) {
            if ((zeichen >= 'a' && zeichen <= 'z') || (zeichen >= '0' && zeichen <= '9')) {
                ergebnis.append(zeichen);
            }
        }
        return ergebnis.toString();
    }
}
