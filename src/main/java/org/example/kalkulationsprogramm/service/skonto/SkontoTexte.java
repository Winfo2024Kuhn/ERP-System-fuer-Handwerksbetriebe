package org.example.kalkulationsprogramm.service.skonto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.util.Geldtext;
import org.example.kalkulationsprogramm.util.Platzhalter;

/**
 * Skonto als Text: der Satz und die sechs Platzhalter, für PDF, Mail, automatische Auftragsbestätigung und
 * digitale Freigabe dieselben Werte (rein, ohne Spring). Ohne Skonto ist alles leer.
 */
public final class SkontoTexte {

    public static final String SATZ = "SKONTO";
    public static final String PROZENT = "SKONTO_PROZENT";
    public static final String TAGE = "SKONTO_TAGE";
    public static final String FRIST = "SKONTO_DATUM";
    public static final String BETRAG = "SKONTO_BETRAG";
    public static final String ZAHLBETRAG = "SKONTO_ZAHLBETRAG";

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final List<String> ALLE = List.of(SATZ, PROZENT, TAGE, FRIST, BETRAG, ZAHLBETRAG);
    private static final Set<String> NAMEN = Set.copyOf(ALLE);

    /** Leerraum und Formatierung um den Platzhalter; possessiv und mit Obergrenze (kein ReDoS). */
    private static final String LEER = "(?:\\s|\\u00A0|&nbsp;|"
            + "</?+(?:span|strong|b|em|i|u|font)(?:\\s[^<>]{0,500}+)?+>|<br\\s*+/?+>)*+";
    private static final String NUR_SATZ = Platzhalter.regex(SATZ);
    private static final Pattern ABSATZ = Pattern.compile(
            "<(p|div|li)(?:\\s[^<>]{0,500}+)?+>" + LEER + NUR_SATZ + LEER + "</\\1\\s*+>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ZEILE = Pattern.compile("^[ \\t]*+" + NUR_SATZ + "[ \\t]*+(?:\\r?\\n|$)",
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);

    private SkontoTexte() {
    }

    /** Alle sechs Platzhalter ohne Wert, z. B. für Mahnungen. */
    public static Map<String, String> leer() {
        Map<String, String> werte = new LinkedHashMap<>();
        ALLE.forEach(name -> werte.put(name, ""));
        return werte;
    }

    /**
     * @param datum      Rechnungsdatum; zählt nur auf Rechnungen
     * @param zahlbetrag gedruckter Zahlbetrag brutto; zählt nur auf Rechnungen
     * @return immer alle sechs, leer ohne Skonto oder wenn auf der Rechnung nichts zu zahlen ist
     */
    public static Map<String, String> platzhalter(Skonto skonto, SkontoAnlass anlass, LocalDate datum,
            BigDecimal zahlbetrag) {
        Map<String, String> werte = leer();
        boolean rechnung = anlass == SkontoAnlass.RECHNUNG;
        if (!skonto.istVorhanden() || skonto.tage() == null || anlass == SkontoAnlass.KEINER
                || rechnung && (datum == null || zahlbetrag == null || zahlbetrag.signum() <= 0)) {
            return werte;
        }
        werte.put(PROZENT, skonto.prozentZahl());
        werte.put(TAGE, skonto.tage().toString());
        if (!rechnung) {
            werte.put(SATZ, skonto.prozentText() + " Skonto bei Zahlung innerhalb von " + skonto.tageText()
                    + " nach Rechnungsdatum");
            return werte;
        }
        String frist = DATUM.format(skonto.frist(datum));
        String betrag = Geldtext.euro(skonto.betrag(zahlbetrag));
        String rest = Geldtext.euro(skonto.betragMitSkonto(zahlbetrag));
        werte.put(FRIST, frist);
        werte.put(BETRAG, betrag);
        werte.put(ZAHLBETRAG, rest);
        werte.put(SATZ, "Bei Zahlung bis " + frist + " " + skonto.prozentText() + " Skonto (" + betrag + "): " + rest);
        return werte;
    }

    /** Steht einer der sechs Platzhalter im Text? Fester Text wie „2 % Skonto“ zählt nicht. */
    public static boolean enthaeltPlatzhalter(String text) {
        return Platzhalter.enthaelt(text, NAMEN);
    }

    /**
     * Entfernt Absätze und Zeilen, in denen nur {@code {{SKONTO}}} steht, wenn der Satz leer ist. So bleibt ohne
     * Skonto keine Lücke. Alles andere bleibt unverändert, auch die Platzhalter.
     */
    public static String ohneLeereAbsaetze(String text, Map<String, String> werte) {
        if (!enthaeltPlatzhalter(text) || werte == null || !"".equals(werte.get(SATZ))) {
            return text;
        }
        return ZEILE.matcher(ABSATZ.matcher(text).replaceAll("")).replaceAll("");
    }
}
