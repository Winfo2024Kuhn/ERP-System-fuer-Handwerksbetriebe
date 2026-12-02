package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;

import java.awt.Color;

import static org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine.schrift;
import static org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtTageslistePdf.DATUM;

/**
 * Bausteine der Gesamtübersicht (erste Seite): Kacheln, Erklärzeile, Stundenkonto-Rechnung, Kasten
 * „So wird gerechnet“ und Unterschriftszeilen. Stunden mit „(Std.)“, Abwesenheiten in Tagen.
 */
final class MitarbeiterBerichtUebersichtPdf {

    static final String KEIN_STUNDENKONTO = "Geschäftsführer führen kein Stundenkonto.";
    private static final String RECHNUNG = "So wird gerechnet: Ist = Arbeit + Gutschrift für Urlaub, Krankheit, "
            + "Fortbildung und Feiertage (Zeitausgleich schreibt nichts gut, er baut Überstunden ab). "
            + "Plus/Minus = Ist - Soll. ";
    private static final String STUNDENKONTO_SATZ = "Stundenkonto = Stand vorher + Plus/Minus + Korrekturen. ";
    private static final String EINHEITEN = "Stunden mit zwei Nachkommastellen, Abwesenheiten in den Kacheln in "
            + "Tagen (halber Tag 0,5). Der Bericht endet spätestens gestern.";

    private MitarbeiterBerichtUebersichtPdf() {
    }

    static PdfPTable kacheln(MitarbeiterBerichtDaten b, PdfDesign design) {
        var s = b.summen();
        String[] titel = {"Soll (Std.)", "Arbeit (Std.)", "Ist (Std.)", "Plus/Minus im Zeitraum (Std.)",
            "Urlaub (Tage)", "Krank (Tage)", "Fortbildung (Tage)", "Feiertage (Tage)"};
        String[] werte = {BerichtStunden.text(s.soll()), BerichtStunden.text(s.arbeit()), BerichtStunden.text(s.ist()),
            BerichtStunden.mitVorzeichen(s.differenz()), MitarbeiterBerichtUrlaubPdf.tage(s.urlaubTage()),
            MitarbeiterBerichtUrlaubPdf.tage(s.krankTage()), MitarbeiterBerichtUrlaubPdf.tage(s.fortbildungTage()),
            MitarbeiterBerichtUrlaubPdf.tage(s.feiertagTage())};
        return zeileMitKopf(titel, werte, design, -1);
    }

    static Paragraph erklaerung(MitarbeiterBerichtDaten b) {
        Paragraph absatz = new Paragraph(MitarbeiterBerichtErklaerung.text(b),
                schrift(8.5f, Font.NORMAL, PdfDesign.TEXT_DUNKEL));
        absatz.setSpacingBefore(4f);
        return absatz;
    }

    /** Die Rechnung des Stundenkontos als eine Zeile: Stand vorher + Plus/Minus + Korrekturen = Stand. */
    static PdfPTable stundenkonto(MitarbeiterBerichtDaten.Stundenkonto k, PdfDesign design) {
        String[] titel = {"Stand am " + k.standVorherAm().format(DATUM), "+ Plus/Minus im Zeitraum",
            "+ Korrekturen", "= Stand am " + k.standAm().format(DATUM)};
        String[] werte = {BerichtStunden.mitVorzeichen(k.standVorher()), BerichtStunden.mitVorzeichen(k.plusMinus()),
            BerichtStunden.mitVorzeichen(k.korrekturen()), BerichtStunden.mitVorzeichen(k.stand())};
        return zeileMitKopf(titel, werte, design, werte.length - 1);
    }

    static String soWirdGerechnetText(boolean ohneStundenkonto) {
        return RECHNUNG + (ohneStundenkonto ? "" : STUNDENKONTO_SATZ) + EINHEITEN;
    }

    static PdfPTable soWirdGerechnet(boolean ohneStundenkonto) {
        PdfPTable kasten = new PdfPTable(1);
        kasten.setWidthPercentage(100);
        kasten.setSpacingBefore(8f);
        PdfPCell zelle = new PdfPCell(new Paragraph(soWirdGerechnetText(ohneStundenkonto),
                schrift(7.5f, Font.NORMAL, PdfDesign.TEXT_GEDAEMPFT)));
        zelle.setBackgroundColor(PdfDesign.SUMME_HINTERGRUND);
        zelle.setBorderColor(PdfDesign.RAHMEN);
        zelle.setPadding(5f);
        kasten.addCell(zelle);
        return kasten;
    }

    static PdfPTable unterschrift() {
        PdfPTable tabelle = new PdfPTable(new float[] {1f, 0.2f, 1f});
        tabelle.setWidthPercentage(100);
        tabelle.setSpacingBefore(28f);
        tabelle.addCell(linie("Datum, Unterschrift Mitarbeiter"));
        PdfPCell luecke = new PdfPCell();
        luecke.setBorder(Rectangle.NO_BORDER);
        tabelle.addCell(luecke);
        tabelle.addCell(linie("Datum, Unterschrift Betrieb"));
        return tabelle;
    }

    static Paragraph keinStundenkonto() {
        return PdfBerichtBausteine.hinweis(KEIN_STUNDENKONTO);
    }

    private static PdfPTable zeileMitKopf(String[] titel, String[] werte, PdfDesign design, int fettIndex) {
        PdfPTable tabelle = new PdfPTable(titel.length);
        tabelle.setWidthPercentage(100);
        for (String t : titel) {
            tabelle.addCell(PdfBerichtBausteine.kopfZelle(t, design, Element.ALIGN_CENTER));
        }
        for (int i = 0; i < werte.length; i++) {
            boolean fett = fettIndex < 0 || i == fettIndex;
            Font schrift = schrift(10f, fett ? Font.BOLD : Font.NORMAL, PdfDesign.TEXT_DUNKEL);
            tabelle.addCell(PdfBerichtBausteine.zelle(werte[i], Color.WHITE, Element.ALIGN_CENTER, schrift));
        }
        return tabelle;
    }

    private static PdfPCell linie(String text) {
        PdfPCell zelle = new PdfPCell(new Paragraph(text, schrift(8.5f, Font.NORMAL, PdfDesign.TEXT_GEDAEMPFT)));
        zelle.setBorder(Rectangle.TOP);
        zelle.setBorderColor(PdfDesign.TEXT_GEDAEMPFT);
        zelle.setPaddingTop(4f);
        return zelle;
    }
}
