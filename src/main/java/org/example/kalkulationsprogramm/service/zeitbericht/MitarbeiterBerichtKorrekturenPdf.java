package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;
import org.openpdf.text.Element;
import org.openpdf.text.pdf.PdfPTable;

import java.awt.Color;
import java.util.List;

/**
 * Abschnitt „Korrekturen im Zeitraum“: Datum, Art (Stunden oder Urlaub), Grund und Wert – die einzige Stelle mit dem
 * Grund. Stundenkorrekturen stehen zusätzlich als eigene Zeile in der Rechnung des Stundenkontos.
 */
final class MitarbeiterBerichtKorrekturenPdf {

    /** Längster Grund im Druck (einzeilig). */
    static final int MAX_GRUND = 70;
    /** Bis zu so vielen Korrekturen bleibt der Abschnitt auf der Gesamtübersicht, sonst eigene Seite. */
    static final int MAX_AUF_UEBERSICHT = 6;

    private MitarbeiterBerichtKorrekturenPdf() {
    }

    static PdfPTable tabelle(List<Korrektur> korrekturen, PdfDesign design) {
        PdfPTable tabelle = new PdfPTable(new float[] {1.2f, 1f, 4.5f, 1.3f});
        tabelle.setWidthPercentage(100);
        tabelle.setHeaderRows(1);
        tabelle.addCell(BerichtZellen.kopf("Datum", design, Element.ALIGN_LEFT));
        tabelle.addCell(BerichtZellen.kopf("Art", design, Element.ALIGN_LEFT));
        tabelle.addCell(BerichtZellen.kopf("Grund", design, Element.ALIGN_LEFT));
        tabelle.addCell(BerichtZellen.kopf("Wert", design, Element.ALIGN_RIGHT));
        for (Korrektur k : korrekturen) {
            String grund = DruckTextBegrenzung.begrenze(k.grund(), MAX_GRUND);
            tabelle.addCell(BerichtZellen.zelle(k.datum().format(MitarbeiterBerichtTageslistePdf.DATUM), Color.WHITE,
                    Element.ALIGN_LEFT));
            tabelle.addCell(BerichtZellen.zelle(k.istStunden() ? "Stunden" : "Urlaub", Color.WHITE,
                    Element.ALIGN_LEFT));
            tabelle.addCell(BerichtZellen.zelle(grund == null ? "" : grund, Color.WHITE, Element.ALIGN_LEFT));
            tabelle.addCell(BerichtZellen.zelle(k.istStunden()
                    ? BerichtStunden.mitVorzeichen(k.wert()) + " Std."
                    : MitarbeiterBerichtUrlaubPdf.korrektur(k.wert()) + " Tage", Color.WHITE, Element.ALIGN_RIGHT));
        }
        return tabelle;
    }
}
