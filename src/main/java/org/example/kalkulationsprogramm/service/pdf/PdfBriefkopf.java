package org.example.kalkulationsprogramm.service.pdf;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Image;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;

import static org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine.joinNonEmpty;

/**
 * Briefkopf mit Firmenlogo links und Firmenstammdaten rechts, gemeinsam für die selbst
 * ausgestellten Belege (Quittung, Eigenbeleg, Lohnquittung) und das Monats-Kassenbuch. Wer das
 * Blatt bekommt, sieht auf einen Blick, von welcher Firma es stammt.
 */
public final class PdfBriefkopf {

    private PdfBriefkopf() {
    }

    /**
     * Setzt den Briefkopf an die aktuelle Stelle des Dokuments.
     *
     * <p>Kein Logo: nur der Firmentext rechts (bewusst kein Software-Logo als Ersatz). Keine
     * Firmeninformation: nur das Logo. Fehlt beides, passiert nichts – das PDF bleibt gültig.</p>
     */
    public static void addBriefkopf(Document doc, Firmeninformation firma, Image firmenlogo)
            throws DocumentException {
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
            addFirmendaten(infoCell, firma);
        }
        kopf.addCell(infoCell);

        doc.add(kopf);
    }

    private static void addFirmendaten(PdfPCell infoCell, Firmeninformation firma) {
        Font firmenname = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, PdfDesign.TEXT_DUNKEL);
        Font line       = FontFactory.getFont(FontFactory.HELVETICA, 9, PdfDesign.TEXT_ZELLE);
        Font lineMuted  = FontFactory.getFont(FontFactory.HELVETICA, 8, PdfDesign.TEXT_GEDAEMPFT);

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

    private static void addRightLine(PdfPCell cell, String text, Font font) {
        if (text == null || text.isBlank()) return;
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(Element.ALIGN_RIGHT);
        cell.addElement(p);
    }

    private static String prefix(String prefix, String value) {
        if (value == null || value.isBlank()) return null;
        return prefix + value.trim();
    }
}
