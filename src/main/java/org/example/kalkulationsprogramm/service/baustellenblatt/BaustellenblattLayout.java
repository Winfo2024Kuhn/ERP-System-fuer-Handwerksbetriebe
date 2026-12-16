package org.example.kalkulationsprogramm.service.baustellenblatt;

import java.awt.Color;
import java.io.ByteArrayOutputStream;

import org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.util.PdfWriterFabrik;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Zeichnet das Baustellenblatt: A4 hoch, eine Seite. Oben Titel und Firmenlogo
 * ({@link PdfBerichtBausteine#kopf}), darunter die Angaben als Label/Wert-Paare in zwei Spalten,
 * eine durchgehende Linie in Firmenfarbe und bis zum unteren Rand ein hellgraues 5-mm-Karo zum
 * Zeichnen. Reine Klasse ohne Spring; Daten holt {@link BaustellenblattPdfService}.
 */
public final class BaustellenblattLayout {

    /** Hellgrau für das Karo: deutlich heller als Bleistift, damit Skizzen gut sichtbar bleiben. */
    public static final Color KARO_FARBE = new Color(214, 219, 225);

    /** 5 mm in PDF-Punkten (1 mm = 72 / 25,4 pt). */
    static final float KAESTCHEN = 5f * 72f / 25.4f;
    private static final float KARO_STRICH = 0.35f;
    private static final float LINIE_STRICH = 1.2f;
    private static final float RAND = 36f;

    private BaustellenblattLayout() {
    }

    public static byte[] zeichne(BaustellenblattDaten daten, PdfDesign design) {
        ByteArrayOutputStream ausgabe = new ByteArrayOutputStream();
        Document dokument = new Document(PageSize.A4, RAND, RAND, RAND, RAND);
        try {
            PdfWriter writer = PdfWriterFabrik.writer(dokument, ausgabe);
            dokument.open();
            PdfBerichtBausteine.kopf(dokument, design, "Baustellenblatt", null);
            dokument.add(angaben(daten));

            PdfContentByte inhalt = writer.getDirectContent();
            float y = writer.getVerticalPosition(true) - 8f;
            linie(inhalt, dokument, y, design.akzent());
            y -= 16f;
            ColumnText.showTextAligned(inhalt, Element.ALIGN_LEFT,
                    new Phrase("Skizzen & Notizen", PdfBerichtBausteine.schrift(8f, Font.NORMAL, PdfDesign.TEXT_GEDAEMPFT)),
                    dokument.left(), y, 0);
            karo(inhalt, dokument.left(), dokument.right(), y - 6f, dokument.bottom());
            dokument.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("Baustellenblatt konnte nicht erzeugt werden.", e);
        }
        return ausgabe.toByteArray();
    }

    private static PdfPTable angaben(BaustellenblattDaten daten) throws DocumentException {
        PdfPTable tabelle = new PdfPTable(new float[] {16f, 34f, 16f, 34f});
        tabelle.setWidthPercentage(100);
        paar(tabelle, "Projekt", daten.projekt());
        paar(tabelle, daten.nummerLabel(), daten.nummer());
        paar(tabelle, "Kunde", daten.kunde());
        paar(tabelle, "Kundennummer", daten.kundennummer());
        paar(tabelle, "Adresse", daten.adresse());
        paar(tabelle, "Druckdatum", daten.druckdatum());
        return tabelle;
    }

    private static void paar(PdfPTable tabelle, String label, String wert) {
        tabelle.addCell(zelle(label, PdfBerichtBausteine.schrift(9f, Font.BOLD, PdfDesign.TEXT_GEDAEMPFT)));
        tabelle.addCell(zelle(wert, PdfBerichtBausteine.schrift(10.5f, Font.NORMAL, PdfDesign.TEXT_DUNKEL)));
    }

    private static PdfPCell zelle(String text, Font schrift) {
        PdfPCell zelle = new PdfPCell(new Phrase(text, schrift));
        zelle.setBorder(Rectangle.NO_BORDER);
        zelle.setPaddingTop(3f);
        zelle.setPaddingBottom(5f);
        zelle.setPaddingLeft(0f);
        return zelle;
    }

    private static void linie(PdfContentByte inhalt, Document dokument, float y, Color farbe) {
        inhalt.saveState();
        inhalt.setColorStroke(farbe);
        inhalt.setLineWidth(LINIE_STRICH);
        inhalt.moveTo(dokument.left(), y);
        inhalt.lineTo(dokument.right(), y);
        inhalt.stroke();
        inhalt.restoreState();
    }

    /**
     * Karo aus ganzen 5-mm-Kästchen, oben bündig an {@code oben}, links an {@code links}. Was rechts
     * oder unten nicht mehr für ein ganzes Kästchen reicht, bleibt frei.
     */
    private static void karo(PdfContentByte inhalt, float links, float rechts, float oben, float unten) {
        int spalten = (int) Math.floor((rechts - links) / KAESTCHEN);
        int zeilen = (int) Math.floor((oben - unten) / KAESTCHEN);
        if (spalten <= 0 || zeilen <= 0) {
            return;
        }
        float rechtsBuendig = links + spalten * KAESTCHEN;
        float untenBuendig = oben - zeilen * KAESTCHEN;
        inhalt.saveState();
        inhalt.setColorStroke(KARO_FARBE);
        inhalt.setLineWidth(KARO_STRICH);
        for (int i = 0; i <= spalten; i++) {
            float x = links + i * KAESTCHEN;
            inhalt.moveTo(x, oben);
            inhalt.lineTo(x, untenBuendig);
        }
        for (int i = 0; i <= zeilen; i++) {
            float y = oben - i * KAESTCHEN;
            inhalt.moveTo(links, y);
            inhalt.lineTo(rechtsBuendig, y);
        }
        inhalt.stroke();
        inhalt.restoreState();
    }
}
