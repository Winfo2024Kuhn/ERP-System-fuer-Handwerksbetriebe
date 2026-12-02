package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Summen;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;
import org.openpdf.text.Element;
import org.openpdf.text.pdf.PdfPTable;

import java.awt.Color;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Tagesliste: je Tag Soll, Arbeit, Abwesenheit (Art und Gutschrift), Plus/Minus und Hinweis, jede Zeile einzeilig.
 * Jede Zeile geht auf: Arbeit + Gutschrift − Soll = Plus/Minus. Nach jedem Sonntag (und am Ende der Liste) folgt
 * eine hervorgehobene Wochenzeile mit Soll, Arbeit, Gutschrift und Plus/Minus der Woche.
 *
 * <p>Ein Monat mit 31 Tagen und sechs Wochenzeilen passt so auf eine A4-Seite (geprüft mit einem
 * Jahresbericht in {@code MitarbeiterBerichtPdfServiceTest}).
 */
final class MitarbeiterBerichtTageslistePdf {

    static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    /** Längster Hinweis in einer Zeile; mehr wird mit „…“ gekürzt statt umbrochen. */
    static final int MAX_HINWEIS = 58;
    private static final String[] TITEL = {"Datum", "Soll", "Arbeit", "Abwesenheit", "Plus/Minus", "Hinweis"};

    private MitarbeiterBerichtTageslistePdf() {
    }

    /** Tabelle für die übergebenen Tage (ein Monat oder der ganze kurze Zeitraum). */
    static PdfPTable tabelle(List<Tag> tage, List<Korrektur> alleKorrekturen, PdfDesign design) {
        PdfPTable tabelle = new PdfPTable(new float[] {1.55f, 0.75f, 0.75f, 1.35f, 0.9f, 3.7f});
        tabelle.setWidthPercentage(100);
        tabelle.setHeaderRows(1);
        for (String t : TITEL) {
            boolean links = t.equals("Datum") || t.equals("Abwesenheit") || t.equals("Hinweis");
            tabelle.addCell(BerichtZellen.kopf(t, design, links ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT));
        }
        Map<LocalDate, List<Korrektur>> korrekturen = alleKorrekturen.stream()
                .collect(Collectors.groupingBy(Korrektur::datum));
        Iterator<BerichtAbschnitte.Abschnitt> wochen = BerichtAbschnitte.wochen(tage).iterator();
        BerichtAbschnitte.Abschnitt woche = wochen.hasNext() ? wochen.next() : null;
        for (Tag t : tage) {
            tag(tabelle, t, korrekturen.getOrDefault(t.datum(), List.of()));
            if (woche != null && t.datum().equals(woche.bis())) {
                woche(tabelle, woche, design);
                woche = wochen.hasNext() ? wochen.next() : null;
            }
        }
        return tabelle;
    }

    private static void tag(PdfPTable tabelle, Tag t, List<Korrektur> korrekturen) {
        boolean wochenende = t.datum().getDayOfWeek().getValue() >= 6;
        Color hg = wochenende ? PdfDesign.SUMME_HINTERGRUND : Color.WHITE;
        int rechts = Element.ALIGN_RIGHT;
        String wochentag = t.datum().getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.GERMAN).replace(".", "");
        String hinweis = DruckTextBegrenzung.begrenze(String.join("; ", TagesTexte.hinweise(t, korrekturen)),
                MAX_HINWEIS);
        tabelle.addCell(BerichtZellen.zelle(wochentag + " " + t.datum().format(DATUM), hg, Element.ALIGN_LEFT));
        tabelle.addCell(BerichtZellen.zelle(BerichtStunden.leerBeiNull(t.soll()), hg, rechts));
        tabelle.addCell(BerichtZellen.zelle(BerichtStunden.leerBeiNull(t.arbeit()), hg, rechts));
        tabelle.addCell(BerichtZellen.zelle(TagesTexte.abwesenheit(t), hg, Element.ALIGN_LEFT));
        tabelle.addCell(BerichtZellen.zelle(leererTag(t) ? "" : BerichtStunden.mitVorzeichen(t.differenz()), hg,
                rechts));
        tabelle.addCell(BerichtZellen.zelle(hinweis == null ? "" : hinweis, hg, Element.ALIGN_LEFT));
    }

    /** Ohne Soll, Arbeit und Gutschrift gibt es nichts zu rechnen – die Zeile bleibt ruhig. */
    private static boolean leererTag(Tag t) {
        return t.soll().signum() == 0 && t.arbeit().signum() == 0 && t.gutschrift().signum() == 0;
    }

    /** Wochenzeile: „Woche“ in der Datumsspalte, der Zeitraum in der Hinweisspalte (passt so einzeilig). */
    private static void woche(PdfPTable tabelle, BerichtAbschnitte.Abschnitt woche, PdfDesign design) {
        Summen s = woche.summen();
        Color hg = design.akzentHell();
        int rechts = Element.ALIGN_RIGHT;
        tabelle.addCell(BerichtZellen.fett("Woche", hg, Element.ALIGN_LEFT));
        tabelle.addCell(BerichtZellen.fett(BerichtStunden.text(s.soll()), hg, rechts));
        tabelle.addCell(BerichtZellen.fett(BerichtStunden.text(s.arbeit()), hg, rechts));
        tabelle.addCell(BerichtZellen.fett(BerichtStunden.leerBeiNull(s.gutschrift()), hg, rechts));
        tabelle.addCell(BerichtZellen.fett(BerichtStunden.mitVorzeichen(s.differenz()), hg, rechts));
        tabelle.addCell(BerichtZellen.fett(woche.von().format(DATUM) + "–" + woche.bis().format(DATUM), hg,
                Element.ALIGN_LEFT));
    }
}
