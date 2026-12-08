package org.example.kalkulationsprogramm.service.bwa;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest aus dem Text einer BWA-Auswertung (DATEV-BWA Nr. 1 im Vorjahresvergleich) das
 * „Ergebnis vor Steuern“ seit Jahresbeginn des laufenden Jahres. Rückfall, wenn diese Zeile fehlt:
 * „Vorläufiges Ergebnis“. Reine Klasse ohne Spring, ohne KI – nichts verlässt den Server.
 *
 * <p><b>Spalten im Vorjahresvergleich:</b> Monat, Vorjahresmonat, Veränderung, % | Jahr bisher,
 * Vorjahr bisher, Veränderung, %. Die Prozentspalten dürfen leer sein. Gelesen wird nur, was sich
 * selbst bestätigt: Monat − Vorjahresmonat muss die Veränderung ergeben, und genau ein späterer
 * Dreier „Jahr bisher − Vorjahr bisher = Veränderung“ muss passen. Sonst {@code null} – es wird nie
 * geraten (etwa bei einem Kurzbericht mit Prozent- statt Vorjahresspalten).</p>
 *
 * <p>Muster ReDoS-sicher (possessiv), überlange Zeilen werden gekürzt.</p>
 */
public final class BwaErgebnisLeser {

    private static final int MAX_ZEILENLAENGE = 1_000;
    private static final int MAX_ZEILEN = 50_000;
    private static final BigDecimal TOLERANZ = new BigDecimal("0.02");

    private static final Pattern ERGEBNIS_VOR_STEUERN = Pattern.compile("(?iu)^\\h*+ergebnis\\h++vor\\h++steuern(.*+)$");
    private static final Pattern VORLAEUFIGES_ERGEBNIS =
            Pattern.compile("(?iu)^\\h*+vorl(?:ä|ae)ufiges\\h++ergebnis(.*+)$");
    /** Deutscher Betrag „1.234,56“ / „-1.234,56“ / „1.234,56-“. */
    private static final Pattern BETRAG =
            Pattern.compile("(?<![\\d.,])(-?+)(\\d{1,3}+(?:\\.\\d{3})++|\\d++),(\\d{2})(?![\\d,.])(-?+)");

    private BwaErgebnisLeser() {
    }

    /** Wert seit Jahresbeginn; {@code null}, wenn er sich nicht sicher lesen lässt. */
    public static BigDecimal ergebnisVorSteuernKumuliert(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        String[] zeilen = text.split("\\R", MAX_ZEILEN + 1);
        BigDecimal wert = suche(zeilen, ERGEBNIS_VOR_STEUERN);
        return wert != null ? wert : suche(zeilen, VORLAEUFIGES_ERGEBNIS);
    }

    private static BigDecimal suche(String[] zeilen, Pattern label) {
        int anzahl = Math.min(zeilen.length, MAX_ZEILEN);
        for (int i = 0; i < anzahl; i++) {
            String zeile = zeilen[i].length() > MAX_ZEILENLAENGE ? zeilen[i].substring(0, MAX_ZEILENLAENGE) : zeilen[i];
            Matcher m = label.matcher(zeile);
            if (m.matches()) {
                BigDecimal wert = kumuliert(betraege(m.group(1)));
                if (wert != null) {
                    return wert;
                }
            }
        }
        return null;
    }

    private static List<BigDecimal> betraege(String rest) {
        List<BigDecimal> werte = new ArrayList<>();
        Matcher m = BETRAG.matcher(rest);
        while (m.find()) {
            BigDecimal wert = new BigDecimal(m.group(2).replace(".", "") + "." + m.group(3));
            werte.add(!m.group(1).isEmpty() || !m.group(4).isEmpty() ? wert.negate() : wert);
        }
        return werte;
    }

    /**
     * Erwartet [Monat, Vorjahresmonat, Veränderung, (%), Jahr bisher, Vorjahr bisher, Veränderung, (%)].
     * Liefert „Jahr bisher“, wenn genau eine Stelle für den zweiten Dreier passt.
     */
    private static BigDecimal kumuliert(List<BigDecimal> w) {
        if (w.size() < 6 || w.size() > 8 || !dreierPasst(w, 0)) {
            return null;
        }
        BigDecimal treffer = null;
        for (int start = 3; start <= 4 && start + 2 < w.size(); start++) {
            if (dreierPasst(w, start)) {
                if (treffer != null) {
                    return null;
                }
                treffer = w.get(start);
            }
        }
        return treffer;
    }

    private static boolean dreierPasst(List<BigDecimal> w, int start) {
        BigDecimal differenz = w.get(start).subtract(w.get(start + 1));
        return differenz.subtract(w.get(start + 2)).abs().compareTo(TOLERANZ) <= 0;
    }
}
