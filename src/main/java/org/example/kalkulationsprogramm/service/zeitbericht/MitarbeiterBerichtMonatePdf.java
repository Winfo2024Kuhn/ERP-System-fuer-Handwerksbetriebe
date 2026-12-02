package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;
import org.openpdf.text.Element;
import org.openpdf.text.pdf.PdfPTable;

import java.awt.Color;
import java.math.BigDecimal;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * „Monat für Monat“ ({@link BerichtMonate}): die Übersichtstabelle auf der ersten Seite (eine Zeile je Monat und
 * eine Summenzeile = Kacheln) und die kleine Monatszeile oben auf jeder Monatsseite mit denselben Zahlen. Das
 * Stundenkonto der letzten Zeile ist der Stand am Ende des Berichts; bei Geschäftsführern entfällt die Spalte.
 */
final class MitarbeiterBerichtMonatePdf {

    private static final String STUNDENKONTO = "Stundenkonto (Std.)";

    private MitarbeiterBerichtMonatePdf() {
    }

    /** Längster Mitarbeitername in der Monatsüberschrift (Rest mit „…“), damit sie einzeilig bleibt. */
    static final int MAX_NAME = 40;

    /** „November 2026 · Max Mustermann“ – Überschrift der Monatsseite. */
    static String ueberschrift(BerichtMonate.Monat m, String mitarbeiter) {
        String name = DruckTextBegrenzung.begrenze(mitarbeiter, MAX_NAME);
        return name == null ? name(m) : name(m) + " · " + name;
    }

    static String name(BerichtMonate.Monat m) {
        return m.von().getMonth().getDisplayName(TextStyle.FULL, Locale.GERMAN) + " " + m.von().getYear();
    }

    static PdfPTable tabelle(MitarbeiterBerichtDaten bericht, PdfDesign design) {
        boolean mitKonto = !bericht.ohneStundenkonto();
        List<String> titel = new ArrayList<>(List.of("Monat", "Soll (Std.)", "Ist (Std.)", "Plus/Minus (Std.)",
                "Korrekturen (Std.)"));
        if (mitKonto) {
            titel.add(STUNDENKONTO);
        }
        titel.addAll(List.of("Urlaub (Tage)", "Resturlaub (Tage)"));
        PdfPTable tabelle = new PdfPTable(titel.size());
        tabelle.setWidthPercentage(100);
        tabelle.setHeaderRows(1);
        titel.forEach(t -> tabelle.addCell(BerichtZellen.kopf(t, design,
                t.equals("Monat") ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT)));
        List<BerichtMonate.Monat> monate = bericht.monate();
        for (BerichtMonate.Monat m : monate) {
            zeile(tabelle, mitKonto, Color.WHITE, false, name(m), BerichtStunden.text(m.summen().soll()),
                    BerichtStunden.text(m.summen().ist()), BerichtStunden.mitVorzeichen(m.summen().differenz()),
                    BerichtStunden.mitVorzeichen(m.korrekturen()), BerichtStunden.mitVorzeichen(m.stundenkonto()),
                    MitarbeiterBerichtUrlaubPdf.tage(m.urlaubGenommen()),
                    m.resturlaub() == null ? "–" : MitarbeiterBerichtUrlaubPdf.tage(m.resturlaub()));
        }
        var summen = bericht.summen();
        zeile(tabelle, mitKonto, design.akzentHell(), true, "Summe", BerichtStunden.text(summen.soll()),
                BerichtStunden.text(summen.ist()), BerichtStunden.mitVorzeichen(summen.differenz()),
                BerichtStunden.mitVorzeichen(summe(monate, BerichtMonate.Monat::korrekturen)),
                BerichtStunden.mitVorzeichen(bericht.stundenkonto().stand()),
                MitarbeiterBerichtUrlaubPdf.tage(summen.urlaubTage()), "");
        return tabelle;
    }

    /** Monatszeile oben auf der Monatsseite: dieselben Zahlen wie die Zeile in „Monat für Monat“. */
    static PdfPTable monatszeile(BerichtMonate.Monat m, boolean mitKonto, PdfDesign design) {
        List<String> titel = new ArrayList<>(List.of("Soll (Std.)", "Ist (Std.)", "Plus/Minus (Std.)",
                "Urlaub (Tage)"));
        List<String> werte = new ArrayList<>(List.of(BerichtStunden.text(m.summen().soll()),
                BerichtStunden.text(m.summen().ist()), BerichtStunden.mitVorzeichen(m.summen().differenz()),
                MitarbeiterBerichtUrlaubPdf.tage(m.urlaubGenommen())));
        if (mitKonto) {
            titel.add("Stundenkonto am Monatsende (Std.)");
            werte.add(BerichtStunden.mitVorzeichen(m.stundenkonto()));
        }
        PdfPTable tabelle = new PdfPTable(titel.size());
        tabelle.setWidthPercentage(100);
        tabelle.setSpacingAfter(6f);
        titel.forEach(t -> tabelle.addCell(BerichtZellen.kopf(t, design, Element.ALIGN_CENTER)));
        werte.forEach(w -> tabelle.addCell(BerichtZellen.fett(w, Color.WHITE, Element.ALIGN_CENTER)));
        return tabelle;
    }

    private static void zeile(PdfPTable tabelle, boolean mitKonto, Color hg, boolean fett, String... werte) {
        for (int i = 0; i < werte.length; i++) {
            if (!mitKonto && i == 5) {
                continue;
            }
            int ausrichtung = i == 0 ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT;
            tabelle.addCell(fett ? BerichtZellen.fett(werte[i], hg, ausrichtung)
                    : BerichtZellen.zelle(werte[i], hg, ausrichtung));
        }
    }

    private static BigDecimal summe(List<BerichtMonate.Monat> monate, Function<BerichtMonate.Monat, BigDecimal> w) {
        return monate.stream().map(w).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
