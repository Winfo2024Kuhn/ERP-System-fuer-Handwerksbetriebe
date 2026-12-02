package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Abwesend;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Texte der Tageszeile im Mitarbeiter-Bericht: die Spalte „Abwesenheit“ (Art und Gutschrift-Stunden) und die
 * Spalte „Hinweis“ mit kurzen Erklärungen in Handwerker-Sprache. Keine Buchungsnotizen oder Projektnamen; der
 * Grund einer Korrektur steht nur einmal im PDF, in „Korrekturen im Zeitraum“ auf der Gesamtübersicht.
 *
 * <p>Jede Zeile bleibt nachrechenbar: Arbeit + Stunden in der Spalte + Stunden im Hinweis − Soll = Plus/Minus.
 */
public final class TagesTexte {

    private TagesTexte() {
    }

    /**
     * z. B. „Urlaub 3,50“, „Feiertag 7,00“ – nur die Gutschrift der genannten Art; weitere Abwesenheiten des Tages
     * stehen mit ihren Stunden im Hinweis. Zeitausgleich und Tage ohne Gutschrift ohne Stunden.
     */
    public static String abwesenheit(Tag tag) {
        Abwesenheitsart art = tag.art();
        if (art == null) {
            return "";
        }
        String stunden = BerichtStunden.leerBeiNull(gutschriftDerSpalte(tag));
        return stunden.isEmpty() ? art.bezeichnung() : art.bezeichnung() + " " + stunden;
    }

    private static BigDecimal gutschriftDerSpalte(Tag tag) {
        if (tag.art() == Abwesenheitsart.FEIERTAG) {
            return tag.feiertagStunden();
        }
        return tag.abwesenheiten().isEmpty() ? BigDecimal.ZERO : tag.abwesenheiten().get(0).gutschrift();
    }

    public static List<String> hinweise(Tag tag, List<Korrektur> korrekturenDesTages) {
        List<String> hinweise = new ArrayList<>();
        if (tag.feiertag() != null) {
            hinweise.add(feiertag(tag));
        }
        for (int i = 0; i < tag.abwesenheiten().size(); i++) {
            Abwesend a = tag.abwesenheiten().get(i);
            boolean inDerSpalte = i == 0 && tag.art() == a.art();
            String text = abwesenheit(a, inDerSpalte);
            if (text != null) {
                hinweise.add(text);
            }
        }
        if (keinEintrag(tag)) {
            hinweise.add("Kein Eintrag an einem Arbeitstag");
        }
        korrekturenDesTages.forEach(k -> hinweise.add(korrektur(k)));
        return hinweise;
    }

    private static String feiertag(Tag tag) {
        if (tag.feiertagStunden().signum() <= 0) {
            return tag.feiertag();
        }
        return tag.feiertagStunden().compareTo(tag.soll()) < 0
                ? tag.feiertag() + ": halber Feiertag"
                : tag.feiertag() + ": zählt wie gearbeitet";
    }

    /**
     * Urlaub immer mit Umfang (und mit Stunden, wenn er nicht in der Spalte steht); andere Arten nur, wenn sie
     * nicht schon in der Spalte stehen.
     */
    private static String abwesenheit(Abwesend a, boolean inDerSpalte) {
        return switch (a.art()) {
            case URLAUB -> "Urlaub " + MitarbeiterBerichtUrlaubPdf.tagesanteil(a.tage())
                    + (inDerSpalte ? "" : " (" + BerichtStunden.text(a.stunden()) + ")");
            case ZEITAUSGLEICH -> "Zeitausgleich: baut Überstunden ab";
            default -> inDerSpalte ? null : a.art().bezeichnung() + " " + BerichtStunden.text(a.stunden());
        };
    }

    private static boolean keinEintrag(Tag tag) {
        return tag.soll().signum() > 0 && tag.arbeit().signum() == 0 && tag.abwesenheiten().isEmpty()
                && tag.feiertag() == null;
    }

    /** „Korrektur +1,50 (siehe Übersicht)“ – Grund und Datum stehen in „Korrekturen im Zeitraum“. */
    private static String korrektur(Korrektur k) {
        return k.istStunden()
                ? "Korrektur " + BerichtStunden.mitVorzeichen(k.wert()) + " (siehe Übersicht)"
                : "Urlaubskorrektur " + MitarbeiterBerichtUrlaubPdf.korrektur(k.wert()) + " Tage (siehe Übersicht)";
    }
}
