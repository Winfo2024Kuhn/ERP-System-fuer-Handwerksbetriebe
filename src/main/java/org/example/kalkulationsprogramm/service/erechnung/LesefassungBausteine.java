package org.example.kalkulationsprogramm.service.erechnung;

import java.awt.Color;
import java.util.List;

import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Angabe;
import org.example.kalkulationsprogramm.util.PdfSchriften;
import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfTemplate;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Schriften, Zellen und die Fußzeile der Lesefassung. Hält {@link ERechnungLesefassungLayout}
 * klein: dort steht, <i>was</i> wohin kommt, hier, <i>wie</i> es aussieht.
 */
final class LesefassungBausteine {

    static final Color GRAU = new Color(0x78, 0x71, 0x6c);
    static final Color LINIE = new Color(0xd6, 0xd3, 0xd1);
    static final Color KOPF_GRUND = new Color(0xf5, 0xf5, 0xf4);

    static final Font TITEL = PdfSchriften.betreff(15f, PdfSchriften.TEXTFARBE);
    static final Font NAME = PdfSchriften.brieftext(10.5f, Font.BOLD, PdfSchriften.TEXTFARBE);
    static final Font TEXT = PdfSchriften.brieftext(8.5f, PdfSchriften.TEXTFARBE);
    static final Font FETT = PdfSchriften.brieftext(8.5f, Font.BOLD, PdfSchriften.TEXTFARBE);
    static final Font SUMME = PdfSchriften.brieftext(10f, Font.BOLD, PdfSchriften.TEXTFARBE);
    static final Font KLEIN = PdfSchriften.brieftext(7.2f, GRAU);
    static final Font MARKE = PdfSchriften.brieftext(7.2f, Font.BOLD, GRAU);
    static final Font FUSS = PdfSchriften.brieftext(7f, GRAU);

    private LesefassungBausteine() {
    }

    /** Tabelle über die volle Breite mit Spalten im angegebenen Verhältnis. */
    static PdfPTable tabelle(float... spalten) {
        PdfPTable tabelle = new PdfPTable(spalten);
        tabelle.setWidthPercentage(100f);
        return tabelle;
    }

    /** Rahmenlose Zelle mit Text; {@code \n} im Text bricht die Zeile. */
    static PdfPCell zelle(String text, Font schrift, int ausrichtung) {
        return zelle(new Phrase(text == null ? "" : text, schrift), ausrichtung);
    }

    static PdfPCell zelle(Phrase inhalt, int ausrichtung) {
        PdfPCell zelle = new PdfPCell(inhalt);
        zelle.setBorder(Rectangle.NO_BORDER);
        zelle.setHorizontalAlignment(ausrichtung);
        zelle.setVerticalAlignment(Element.ALIGN_TOP);
        zelle.setPadding(0f);
        zelle.setPaddingBottom(2.5f);
        zelle.setLeading(0f, 1.3f);
        return zelle;
    }

    /** Rahmenlose Zelle, die eine ganze Tabelle trägt. */
    static PdfPCell huelle(PdfPTable inhalt) {
        PdfPCell zelle = new PdfPCell(inhalt);
        zelle.setBorder(Rectangle.NO_BORDER);
        zelle.setPadding(0f);
        return zelle;
    }

    static PdfPCell mitAbstand(PdfPCell zelle, float links, float rechts) {
        zelle.setPaddingLeft(links);
        zelle.setPaddingRight(rechts);
        return zelle;
    }

    static PdfPCell mitLinieUnten(PdfPCell zelle) {
        zelle.setBorder(Rectangle.BOTTOM);
        zelle.setBorderColor(LINIE);
        zelle.setBorderWidth(0.5f);
        return zelle;
    }

    /** Hängt eine weitere Zeile in kleinerer oder anderer Schrift an eine Phrase an. */
    static void zeile(Phrase ziel, String text, Font schrift) {
        if (text == null || text.isBlank()) {
            return;
        }
        if (!ziel.isEmpty()) {
            ziel.add(Chunk.NEWLINE);
        }
        ziel.add(new Chunk(text, schrift));
    }

    /** Zweispaltige Liste „Name – Wert“. */
    static PdfPTable angaben(List<Angabe> angaben, float nameBreite, float wertBreite) {
        PdfPTable tabelle = tabelle(nameBreite, wertBreite);
        for (Angabe angabe : angaben) {
            tabelle.addCell(zelle(angabe.name(), KLEIN, Element.ALIGN_LEFT));
            tabelle.addCell(zelle(angabe.wert(), TEXT, Element.ALIGN_LEFT));
        }
        return tabelle;
    }

    /**
     * Fußzeile auf jeder Seite, innerhalb des druckbaren Bereichs: links der Vermerk, rechts
     * „Rechnung 4711 · Seite 1 von 2“. Die Gesamtzahl wird am Ende nachgetragen.
     */
    static final class Fusszeile extends PdfPageEventHelper {

        private final String vermerk;
        private final String kennung;
        private final float grundlinie;
        private final BaseFont schrift = FUSS.getCalculatedBaseFont(false);
        private PdfTemplate gesamt;

        Fusszeile(String vermerk, String kennung, float grundlinie) {
            this.vermerk = vermerk;
            this.kennung = kennung;
            this.grundlinie = grundlinie;
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            gesamt = writer.getDirectContent().createTemplate(30f, 10f);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte inhalt = writer.getDirectContent();
            float groesse = FUSS.getSize();
            String seite = (kennung == null ? "" : kennung + " · ") + "Seite " + writer.getPageNumber() + " von ";
            float platzGesamt = schrift.getWidthPoint("000", groesse);
            float rechts = document.right() - platzGesamt;
            inhalt.saveState();
            inhalt.setColorStroke(LINIE);
            inhalt.setLineWidth(0.5f);
            inhalt.moveTo(document.left(), grundlinie + 10f);
            inhalt.lineTo(document.right(), grundlinie + 10f);
            inhalt.stroke();
            inhalt.setColorFill(GRAU);
            inhalt.beginText();
            inhalt.setFontAndSize(schrift, groesse);
            inhalt.showTextAligned(Element.ALIGN_LEFT, vermerk, document.left(), grundlinie, 0f);
            inhalt.showTextAligned(Element.ALIGN_RIGHT, seite, rechts, grundlinie, 0f);
            inhalt.endText();
            inhalt.restoreState();
            inhalt.addTemplate(gesamt, rechts, grundlinie);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            gesamt.setColorFill(GRAU);
            gesamt.beginText();
            gesamt.setFontAndSize(schrift, FUSS.getSize());
            gesamt.showText(String.valueOf(writer.getPageNumber() - 1));
            gesamt.endText();
        }
    }
}
