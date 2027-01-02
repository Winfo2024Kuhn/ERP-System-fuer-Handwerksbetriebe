package org.example.kalkulationsprogramm.service.rechnungpdf;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.service.RechnungPdfService.FormBlockDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.KopfdatenDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.RechnungDto;
import org.example.kalkulationsprogramm.service.skonto.SkontoTexte;
import org.example.kalkulationsprogramm.util.PdfSchriften;
import org.openpdf.text.Font;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;

/**
 * Skonto unter dem Summenblock, der Normalfall ohne Textbaustein. Fehlt, sobald das Skonto schon über einen
 * Platzhalter im Text oder auf der ersten Seite der Briefvorlage steht: Sonst stünde es doppelt da.
 */
public final class SkontoSatz {

    private SkontoSatz() {
    }

    static void haengeAn(PdfPTable summen, RechnungDto daten, BigDecimal zahlbetrag) {
        String satz = platzhalter(daten.kopfdaten(), zahlbetrag).get(SkontoTexte.SATZ);
        if (satz.isEmpty() || daten.kopfdaten().skontoImText() || stehtInDerVorlage(daten.formBlocks())) {
            return;
        }
        PdfPCell zelle = new PdfPCell(new Phrase(satz, PdfSchriften.brieftext(10, Font.NORMAL, PdfSchriften.TEXTFARBE)));
        zelle.setBorder(Rectangle.NO_BORDER);
        zelle.setColspan(3);
        zelle.setPaddingTop(6f);
        zelle.setPaddingBottom(3f);
        summen.addCell(zelle);
    }

    /** Werte für die Briefvorlage, gerechnet vom gedruckten Zahlbetrag. */
    public static Map<String, String> platzhalter(RechnungDto daten) {
        return enthaeltPlatzhalter(daten.formBlocks())
                ? platzhalter(daten.kopfdaten(), RechnungSummenPdf.zahlbetrag(daten)) : SkontoTexte.leer();
    }

    private static Map<String, String> platzhalter(KopfdatenDto kopf, BigDecimal zahlbetrag) {
        return SkontoTexte.platzhalter(kopf.skonto(), kopf.skontoAnlass(), kopf.rechnungsDatum(), zahlbetrag);
    }

    private static boolean enthaeltPlatzhalter(List<FormBlockDto> vorlage) {
        return vorlage != null && vorlage.stream().anyMatch(b -> SkontoTexte.enthaeltPlatzhalter(b.content()));
    }

    /** Nur Seite 1: Ein Platzhalter für Folgeseiten fehlte auf einem einseitigen Dokument ganz. */
    private static boolean stehtInDerVorlage(List<FormBlockDto> vorlage) {
        return vorlage != null && enthaeltPlatzhalter(vorlage.stream().filter(b -> b.page() == 1).toList());
    }
}
