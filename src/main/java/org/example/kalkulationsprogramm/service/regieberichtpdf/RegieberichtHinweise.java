package org.example.kalkulationsprogramm.service.regieberichtpdf;

import org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;

import java.awt.Color;

/**
 * Die beiden Hinweisblöcke des Regieberichts, dass die Zeiten der Lohnabrechnung zugrunde
 * liegen: kurz im Kopf (in der Firmenfarbe), ausführlich am Ende (neutral grau).
 */
public final class RegieberichtHinweise {

    /**
     * Formaler Verbindlichkeitshinweis: erklaert dem Empfaenger, warum die
     * ausgewiesenen Zeiten belastbar sind – sie sind dieselben Zeiten, die der
     * Lohnabrechnung der eingesetzten Mitarbeiter zugrunde liegen.
     */
    private static final String VERBINDLICHKEITS_HINWEIS_TITEL =
            "Verbindlichkeit der ausgewiesenen Zeiten";

    private static final String VERBINDLICHKEITS_HINWEIS_TEXT =
            "Die in diesem Regiebericht aufgeführten Arbeitszeiten stammen unmittelbar aus der "
            + "elektronischen Zeiterfassung und sind identisch mit den Zeiten, die der Lohnabrechnung "
            + "der eingesetzten Mitarbeiter zugrunde liegen. Es handelt sich somit nicht um eine "
            + "gesonderte Aufstellung für Abrechnungszwecke, sondern um denselben Datenbestand, der "
            + "auch gegenüber den Mitarbeitern vergütet wird. Jede Buchung ist einem namentlich "
            + "benannten Mitarbeiter, einem Datum sowie einer Anfangs- und Endzeit zugeordnet und wird "
            + "revisionssicher und unveränderbar protokolliert (GoBD-konforme Aufzeichnung). Eine "
            + "nachträgliche Erhöhung der Zeiten allein zu Abrechnungszwecken ist damit ausgeschlossen. "
            + "Die vorstehende Aufstellung gilt daher als gültiger Nachweis der tatsächlich erbrachten "
            + "Arbeitsleistung.";

    /** Kurzfassung des Hinweises für den Seitenkopf. */
    private static final String VERBINDLICHKEITS_HINWEIS_KURZ =
            "Die ausgewiesenen Zeiten entsprechen exakt den Zeiten, die der Lohnabrechnung der "
            + "eingesetzten Mitarbeiter zugrunde liegen.";

    private RegieberichtHinweise() {
    }

    /**
     * Schmale Hinweiszeile direkt unter dem Dokumentenkopf: macht bereits auf der
     * ersten Bildschirmhoehe deutlich, dass die Zeiten an die Lohnabrechnung gekoppelt sind.
     */
    public static PdfPTable buildKurzHinweis(PdfDesign design) {
        Font kurzFont = PdfBerichtBausteine.schrift(9, Font.BOLD, design.akzent());

        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);

        PdfPCell cell = new PdfPCell(new Phrase(VERBINDLICHKEITS_HINWEIS_KURZ, kurzFont));
        cell.setBackgroundColor(design.akzentHell());
        cell.setBorder(Rectangle.LEFT);
        cell.setBorderColor(design.akzent());
        cell.setBorderWidth(3f);
        cell.setPaddingTop(8f);
        cell.setPaddingBottom(8f);
        cell.setPaddingLeft(10f);
        cell.setPaddingRight(10f);
        table.addCell(cell);
        return table;
    }

    /**
     * Formaler Verbindlichkeitshinweis am Dokumentenende: begruendet die Gueltigkeit
     * der Aufstellung ueber die Kopplung an die Lohnabrechnung und den Audit-Trail.
     */
    public static PdfPTable buildVerbindlichkeitsHinweis() {
        Font hinweisTitelFont = PdfBerichtBausteine.schrift(10, Font.BOLD, PdfDesign.TEXT_DUNKEL);
        Font hinweisTextFont = PdfBerichtBausteine.schrift(8.5f, Font.NORMAL, new Color(71, 85, 105));

        Paragraph titel = new Paragraph(VERBINDLICHKEITS_HINWEIS_TITEL, hinweisTitelFont);
        titel.setSpacingAfter(4f);

        Paragraph text = new Paragraph(VERBINDLICHKEITS_HINWEIS_TEXT, hinweisTextFont);
        text.setAlignment(Element.ALIGN_JUSTIFIED);
        text.setLeading(11f);

        PdfPCell cell = new PdfPCell();
        cell.setBackgroundColor(new Color(248, 250, 252));
        cell.setBorder(Rectangle.BOX);
        cell.setBorderColor(new Color(226, 232, 240));
        cell.setBorderWidth(0.75f);
        cell.setPadding(10f);
        cell.addElement(titel);
        cell.addElement(text);

        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);
        table.setSpacingBefore(10f);
        table.addCell(cell);
        return table;
    }
}
