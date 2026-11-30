package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.util.PdfWriterFabrik;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Erzeugt die beiden Belegarten, die das Programm selbst ausstellt statt sie
 * einzuscannen: die Quittung an einen bar zahlenden Kunden (§ 33 UStDV
 * Kleinbetragsrechnung bzw. § 14 UStG) und den Eigenbeleg (Ersatzbeleg) fuer
 * Ausgaben ohne Fremdbeleg (kein Vorsteuerabzug).
 *
 * <p>Statt einer handschriftlichen Unterschrift tragen beide PDFs unten den
 * Block "Erstellt von &lt;Name&gt; am &lt;Zeitpunkt&gt; Uhr" -- GoBD verlangt
 * nur, dass Ersteller und Zeitpunkt nachvollziehbar und unveraenderbar sind.
 * Der SHA-256-Fingerabdruck der fertigen Datei wird berechnet und im Record
 * {@link ErzeugtesPdf#sha256()} zurueckgegeben, aber bewusst nicht ins PDF
 * gedruckt: den Hash ueber den Inhalt ohne die Hash-Zeile zu berechnen und
 * dann eine Zeile mit genau diesem Hash anzuhaengen waere ein Zirkelschluss.
 * Der Hash landet stattdessen ueber {@code Beleg.dateiHash} an der Buchung,
 * genau dort, wo ihn auch ein gescannter Beleg hat.</p>
 *
 * <p>Layout ist bewusst an {@link BelegeKasseExportPdfService} angelehnt (gleicher
 * Briefkopf, gleiche OpenPDF-Bibliothek). Logo und Firmenfarbe (Titel) kommen aus
 * {@link PdfFirmenDesign}; ohne hinterlegte Farbe bleibt es beim bisherigen Rot.
 * Dieser Service kennt {@code Beleg} nicht und arbeitet ausschliesslich mit den
 * beiden Daten-Records.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BelegPdfService {

    private final FirmeninformationRepository firmeninformationRepository;
    private final PdfFirmenDesign pdfFirmenDesign;

    @Value("${upload.path:uploads}")
    private String uploadPath;

    // Gedaempfte Textfarben aus dem gemeinsamen PDF-Design; die Akzentfarbe (Titel)
    // und das Logo kommen je PDF aus PdfFirmenDesign.laden().
    private static final Color BORDER      = PdfDesign.RAHMEN;
    private static final Color TEXT_DARK   = PdfDesign.TEXT_DUNKEL;
    private static final Color TEXT_MUTED  = PdfDesign.TEXT_GEDAEMPFT;
    private static final Color TEXT_CELL   = PdfDesign.TEXT_ZELLE;
    private static final Color FOOTER_GREY = new Color(148, 163, 184); // slate-400

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TS_FMT   = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private static final BigDecimal UST_DV_GRENZE = new BigDecimal("250");

    /**
     * Kundenquittung zu einer Bareinnahme. Datei liegt unter
     * {@code {upload.path}/belege/<UUID>_Quittung-<datum>.pdf}.
     */
    public ErzeugtesPdf erzeugeQuittung(QuittungDaten daten) {
        List<String[]> zeilen = new ArrayList<>();
        zeilen.add(new String[]{"Betrag", formatEuro(daten.bruttoBetrag()) + " €"});
        zeilen.add(new String[]{"davon MwSt (" + formatProzent(daten.mwstSatz()) + ")",
                formatEuro(mwstBetragAusSatz(daten.bruttoBetrag(), daten.mwstSatz())) + " €"});
        zeilen.add(new String[]{"Datum", daten.datum().format(DATE_FMT)});
        zeilen.add(new String[]{"Von wem", nullToEmpty(daten.vonWem())});
        zeilen.add(new String[]{"Wofür", nullToEmpty(daten.wofuer())});
        if (istGesetzt(daten.sachkontoLabel())) {
            zeilen.add(new String[]{"Konto", daten.sachkontoLabel()});
        }
        if (istGesetzt(daten.rechnungsNummer())) {
            zeilen.add(new String[]{"Zu Rechnung", daten.rechnungsNummer()});
        }

        StringBuilder fusstext = new StringBuilder(
                "Diese Quittung ist der Beleg zur Buchung im Kassenbuch. "
                + "Sie ist kein Kassenbon einer Registrierkasse.");
        if (daten.bruttoBetrag() != null && daten.bruttoBetrag().compareTo(UST_DV_GRENZE) > 0) {
            fusstext.append("\nÜber 250 € braucht der Kunde eine Rechnung mit seinen vollständigen Angaben.");
        }

        return schreibeUndHashe("Quittung", "Quittung", zeilen, fusstext.toString(),
                daten.ersteller(), daten.datum());
    }

    /** Ersatzbeleg (Eigenbeleg) ohne Vorsteuer. */
    public ErzeugtesPdf erzeugeEigenbeleg(EigenbelegDaten daten) {
        List<String[]> zeilen = new ArrayList<>();
        zeilen.add(new String[]{"Betrag", formatEuro(daten.bruttoBetrag()) + " €"});
        zeilen.add(new String[]{"Datum", daten.datum().format(DATE_FMT)});
        zeilen.add(new String[]{"An wen", istGesetzt(daten.anWen()) ? daten.anWen() : "–"});
        zeilen.add(new String[]{"Wofür", nullToEmpty(daten.zweck())});
        zeilen.add(new String[]{"Grund", nullToEmpty(daten.grund())});
        zeilen.add(new String[]{"Bezahlt mit", nullToEmpty(daten.zahlungsart())});
        zeilen.add(new String[]{"Konto", istGesetzt(daten.sachkontoLabel()) ? daten.sachkontoLabel() : "–"});

        String fusstext = "Ohne Fremdbeleg gibt es keine Vorsteuer.";

        return schreibeUndHashe("Ersatzbeleg (Eigenbeleg)", "Ersatzbeleg", zeilen, fusstext,
                daten.ersteller(), daten.datum());
    }

    /**
     * Lohnquittung zu einer Bar-Lohnzahlung (Ehegattengehalt): Nachweis, dass der Lohn pünktlich
     * gezahlt wurde. Mit Unterschriftszeile für die Empfängerin bzw. den Empfänger.
     */
    public ErzeugtesPdf erzeugeLohnquittung(LohnquittungDaten daten) {
        List<String[]> zeilen = new ArrayList<>();
        zeilen.add(new String[]{"Empfänger/in", nullToEmpty(daten.empfaenger())});
        zeilen.add(new String[]{"Lohn für", daten.lohnFuer().getMonth().getDisplayName(TextStyle.FULL, Locale.GERMAN)
                + " " + daten.lohnFuer().getYear()});
        zeilen.add(new String[]{"Betrag", formatEuro(daten.betrag()) + " €"});
        zeilen.add(new String[]{"bar erhalten am", daten.datum().format(DATE_FMT)});
        return schreibeUndHashe("Lohnquittung", "Lohnquittung", zeilen,
                "Den Betrag habe ich bar erhalten.", daten.ersteller(), daten.datum(), true);
    }

    // ===================== Gemeinsames Layout =====================

    /**
     * Baut das PDF im Speicher, schreibt es unter {@code {upload.path}/belege}
     * weg und berechnet erst danach den Fingerabdruck der fertigen Datei.
     */
    private ErzeugtesPdf schreibeUndHashe(String anzeigeTitel, String dateiTitel, List<String[]> zeilen,
                                           String fusstext, Mitarbeiter ersteller, LocalDate datum) {
        return schreibeUndHashe(anzeigeTitel, dateiTitel, zeilen, fusstext, ersteller, datum, false);
    }

    private ErzeugtesPdf schreibeUndHashe(String anzeigeTitel, String dateiTitel, List<String[]> zeilen,
                                           String fusstext, Mitarbeiter ersteller, LocalDate datum,
                                           boolean mitUnterschrift) {
        try {
            byte[] pdf = erzeugePdfBytes(anzeigeTitel, zeilen, fusstext, ersteller, mitUnterschrift);

            Path ordner = Path.of(uploadPath, "belege");
            Files.createDirectories(ordner);

            String originalDateiname = dateiTitel + "-" + datum + ".pdf";
            String gespeicherterDateiname = UUID.randomUUID() + "_" + originalDateiname;
            Path datei = ordner.resolve(gespeicherterDateiname);
            Files.write(datei, pdf);

            String hash = berechneDateiHash(datei);
            return new ErzeugtesPdf(gespeicherterDateiname, originalDateiname, "application/pdf", hash);
        } catch (Exception e) {
            throw new RuntimeException("Fehler beim Erzeugen des Belege-PDFs", e);
        }
    }

    private byte[] erzeugePdfBytes(String titel, List<String[]> zeilen, String fusstext, Mitarbeiter ersteller,
                                   boolean mitUnterschrift) throws DocumentException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // A4 hochkant -- anders als das Kassenbuch-PDF (BelegeKasseExportPdfService), das quer liegt.
        Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
        PdfWriterFabrik.writer(doc, out);
        doc.open();

        PdfDesign design = pdfFirmenDesign.laden();
        Firmeninformation firma = firmeninformationRepository.findFirmeninformation().orElse(null);
        addBriefkopf(doc, firma, design.logo());
        addTitel(doc, titel, design);
        addWerteTabelle(doc, zeilen);
        addFusstext(doc, fusstext);
        if (mitUnterschrift) {
            addUnterschriftZeile(doc);
        }
        addErstellerZeile(doc, ersteller);

        doc.close();
        return out.toByteArray();
    }

    /**
     * Briefkopf mit Firmenlogo (aus dem Firmendesign) links und Firmenstammdaten
     * rechts. Fallbacks: kein Logo hinterlegt: nur Firmen-Text rechts (bewusst kein
     * Software-Logo als Ersatz). Keine Firmeninformation in der DB: nur das Logo.
     * Beides fehlt: stillschweigend ueberspringen -- PDF bleibt valide.
     */
    private void addBriefkopf(Document doc, Firmeninformation firma, Image firmenlogo) throws DocumentException {
        Image logo = firmenlogo == null ? null : Image.getInstance(firmenlogo);
        if (logo == null && firma == null) {
            return;
        }
        PdfPTable kopf = new PdfPTable(new float[]{2f, 5f});
        kopf.setWidthPercentage(100);
        kopf.setSpacingAfter(8f);

        PdfPCell logoCell = new PdfPCell();
        logoCell.setBorder(Rectangle.NO_BORDER);
        logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        if (logo != null) {
            logo.scaleToFit(140, 70);
            logoCell.addElement(logo);
        }
        kopf.addCell(logoCell);

        PdfPCell infoCell = new PdfPCell();
        infoCell.setBorder(Rectangle.NO_BORDER);
        infoCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        infoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

        if (firma != null) {
            Font firmenname = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, TEXT_DARK);
            Font line       = FontFactory.getFont(FontFactory.HELVETICA, 9, TEXT_CELL);
            Font lineMuted  = FontFactory.getFont(FontFactory.HELVETICA, 8, TEXT_MUTED);

            addRightLine(infoCell, firma.getFirmenname(), firmenname);
            addRightLine(infoCell, joinNonEmpty(" ", firma.getStrasse()), line);
            addRightLine(infoCell, joinNonEmpty(" ", firma.getPlz(), firma.getOrt()), line);
            String kontakt = joinNonEmpty(" · ",
                    prefix("Tel. ", firma.getTelefon()),
                    prefix("", firma.getEmail()),
                    prefix("", firma.getWebsite()));
            addRightLine(infoCell, kontakt, lineMuted);
            String steuer = joinNonEmpty(" · ",
                    prefix("St.-Nr. ", firma.getSteuernummer()),
                    prefix("USt-IdNr. ", firma.getUstIdNr()));
            addRightLine(infoCell, steuer, lineMuted);
        }
        kopf.addCell(infoCell);

        doc.add(kopf);
    }

    private void addRightLine(PdfPCell cell, String text, Font font) {
        if (text == null || text.isBlank()) return;
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(Element.ALIGN_RIGHT);
        cell.addElement(p);
    }

    private String joinNonEmpty(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isBlank()) continue;
            if (sb.length() > 0) sb.append(sep);
            sb.append(p.trim());
        }
        return sb.toString();
    }

    private String prefix(String prefix, String value) {
        if (value == null || value.isBlank()) return null;
        return prefix + value.trim();
    }

    /** Titel ("Quittung", "Ersatzbeleg") in der Firmenfarbe. */
    private void addTitel(Document doc, String titel, PdfDesign design) throws DocumentException {
        Font titelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, design.akzent());
        Paragraph p = new Paragraph(titel, titelFont);
        p.setSpacingBefore(4f);
        p.setSpacingAfter(12f);
        doc.add(p);
    }

    /** Zweispaltige Werte-Tabelle: links das Label, rechts der Wert. */
    private void addWerteTabelle(Document doc, List<String[]> zeilen) throws DocumentException {
        PdfPTable t = new PdfPTable(new float[]{2f, 3f});
        t.setWidthPercentage(100);
        t.setSpacingAfter(16f);
        for (String[] zeile : zeilen) {
            t.addCell(labelZelle(zeile[0]));
            t.addCell(wertZelle(zeile[1]));
        }
        doc.add(t);
    }

    private PdfPCell labelZelle(String text) {
        Font f = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, TEXT_CELL);
        PdfPCell c = new PdfPCell(new Phrase(text == null ? "" : text, f));
        c.setHorizontalAlignment(Element.ALIGN_LEFT);
        setzePadding(c);
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(BORDER);
        c.setBorderWidth(0.5f);
        return c;
    }

    private PdfPCell wertZelle(String text) {
        Font f = FontFactory.getFont(FontFactory.HELVETICA, 10, TEXT_DARK);
        PdfPCell c = new PdfPCell(new Phrase(text == null ? "–" : text, f));
        c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        setzePadding(c);
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(BORDER);
        c.setBorderWidth(0.5f);
        return c;
    }

    private void setzePadding(PdfPCell c) {
        c.setPaddingTop(5f);
        c.setPaddingBottom(5f);
        c.setPaddingLeft(5f);
        c.setPaddingRight(5f);
    }

    private void addFusstext(Document doc, String fusstext) throws DocumentException {
        if (fusstext == null || fusstext.isBlank()) return;
        Font f = FontFactory.getFont(FontFactory.HELVETICA, 9, TEXT_MUTED);
        for (String zeile : fusstext.split("\n")) {
            Paragraph p = new Paragraph(zeile, f);
            p.setSpacingBefore(3f);
            doc.add(p);
        }
    }

    /** Linie und Beschriftung für die handschriftliche Unterschrift der Empfängerin/des Empfängers. */
    private void addUnterschriftZeile(Document doc) throws DocumentException {
        Paragraph linie = new Paragraph("______________________________________",
                FontFactory.getFont(FontFactory.HELVETICA, 10, TEXT_DARK));
        linie.setSpacingBefore(40f);
        doc.add(linie);
        doc.add(new Paragraph("Unterschrift Empfänger/in", FontFactory.getFont(FontFactory.HELVETICA, 9, TEXT_MUTED)));
    }

    /**
     * Ersetzt die handschriftliche Unterschrift: Ersteller und Zeitpunkt,
     * nachvollziehbar und unveraenderbar (GoBD, Entscheidung 3 des
     * Orchestrators). Der SHA-256 der Datei wird bewusst NICHT hier gedruckt
     * -- er landet nur im Record {@link ErzeugtesPdf#sha256()}, siehe
     * Klassen-Javadoc.
     */
    private void addErstellerZeile(Document doc, Mitarbeiter ersteller) throws DocumentException {
        Font f = FontFactory.getFont(FontFactory.HELVETICA, 8, FOOTER_GREY);
        String name = ersteller != null
                ? (nullToEmpty(ersteller.getVorname()) + " " + nullToEmpty(ersteller.getNachname())).trim()
                : "";
        String zeile = "Erstellt von " + (name.isEmpty() ? "unbekannt" : name)
                + " am " + LocalDateTime.now().format(TS_FMT) + " Uhr";
        Paragraph p = new Paragraph(zeile, f);
        p.setSpacingBefore(18f);
        doc.add(p);
    }

    // ===================== Zahlen & Hash =====================

    private BigDecimal mwstBetragAusSatz(BigDecimal brutto, BigDecimal satz) {
        if (brutto == null || satz == null || satz.signum() <= 0) return BigDecimal.ZERO;
        BigDecimal faktor = BigDecimal.ONE.add(satz.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));
        BigDecimal netto = brutto.divide(faktor, 2, RoundingMode.HALF_UP);
        return brutto.subtract(netto).setScale(2, RoundingMode.HALF_UP);
    }

    private String formatEuro(BigDecimal v) {
        BigDecimal x = v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP);
        return String.format(java.util.Locale.GERMAN, "%,.2f", x);
    }

    private String formatProzent(BigDecimal satz) {
        if (satz == null) return "0 %";
        return satz.stripTrailingZeros().toPlainString().replace('.', ',') + " %";
    }

    private boolean istGesetzt(String s) {
        return s != null && !s.isBlank();
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /**
     * SHA-256 der gespeicherten PDF-Datei, blockweise gelesen -- eigene Kopie
     * von {@code BelegService.berechneDateiHash} (dort privat, kein Umbau an
     * BelegService).
     */
    private String berechneDateiHash(Path datei) {
        try (InputStream in = Files.newInputStream(datei)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] puffer = new byte[8192];
            int gelesen;
            while ((gelesen = in.read(puffer)) > 0) {
                md.update(puffer, 0, gelesen);
            }
            StringBuilder sb = new StringBuilder(64);
            for (byte b : md.digest()) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("Fingerabdruck fuer PDF {} konnte nicht berechnet werden: {}",
                    datei.getFileName(), e.getMessage());
            return null;
        }
    }

    // ===================== Records =====================

    public record ErzeugtesPdf(String gespeicherterDateiname,
                                String originalDateiname,
                                String mimeType,      // immer "application/pdf"
                                String sha256) {}

    public record QuittungDaten(BigDecimal bruttoBetrag,
                                 BigDecimal mwstSatz,
                                 LocalDate datum,
                                 String vonWem,            // Gegenpartei
                                 String wofuer,            // Beschreibung
                                 String sachkontoLabel,    // "8400 Erlöse 19 %", darf null sein
                                 String rechnungsNummer,   // zugeordnete Ausgangsrechnung, darf null sein
                                 Mitarbeiter ersteller) {}

    public record LohnquittungDaten(BigDecimal betrag,
                                    LocalDate datum,       // Tag der Barzahlung
                                    YearMonth lohnFuer,    // Monat, für den der Lohn ist
                                    String empfaenger,     // "Vorname Nachname"
                                    Mitarbeiter ersteller) {}

    public record EigenbelegDaten(BigDecimal bruttoBetrag,
                                   LocalDate datum,
                                   String anWen,           // Gegenpartei, darf null sein
                                   String zweck,
                                   String grund,            // warum es keinen Fremdbeleg gibt
                                   String zahlungsart,      // "Bar"
                                   String sachkontoLabel,
                                   Mitarbeiter ersteller) {}
}
