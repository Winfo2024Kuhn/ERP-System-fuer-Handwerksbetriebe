package org.example.kalkulationsprogramm.service.bgbescheid;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/**
 * Prüft Jahr, Beitrag und Lohnsumme eines BG-Bescheids aus dem Formular (Text, Dezimalpunkt). Reine
 * Klasse; Meldungen wie im API-Vertrag, in Handwerker-Sprache.
 *
 * <ul>
 *   <li>Jahr: 2000 bis laufendes Jahr + 1.</li>
 *   <li>Beitrag: größer 0, höchstens 9.999.999,99 € (Spalte NUMERIC(12,2)).</li>
 *   <li>Lohnsumme: größer 0, höchstens 999.999.999,99 € (Spalte NUMERIC(14,2)).</li>
 * </ul>
 * Beträge werden auf Cent gerundet (HALF_UP). Erlaubt sind nur Ziffern mit höchstens einem Punkt –
 * kein Komma, keine Exponenten.
 */
final class BgBescheidEingaben {

    static final int ERSTES_JAHR = 2000;
    static final BigDecimal MAX_BEITRAG = new BigDecimal("9999999.99");
    static final BigDecimal MAX_LOHNSUMME = new BigDecimal("999999999.99");

    static final String BEITRAG_MELDUNG = "Bitte den Beitrag laut Bescheid eintragen (größer als 0 €).";
    static final String LOHNSUMME_MELDUNG = "Bitte die Lohnsumme laut Bescheid eintragen (größer als 0 €).";

    /** Ziffern, optional ein Punkt mit Nachkommastellen; possessiv gegen ReDoS. */
    private static final Pattern BETRAG = Pattern.compile("\\d{1,12}+(?:\\.\\d{1,6}+)?+");
    private static final Pattern JAHR = Pattern.compile("\\d{4}+");

    private BgBescheidEingaben() {
    }

    /** @param laufendesJahr heute laut {@code Clock} */
    static int jahr(String roh, int laufendesJahr) {
        String text = roh == null ? "" : roh.strip();
        int letztesJahr = laufendesJahr + 1;
        if (JAHR.matcher(text).matches()) {
            int jahr = Integer.parseInt(text);
            if (jahr >= ERSTES_JAHR && jahr <= letztesJahr) {
                return jahr;
            }
        }
        throw new UngueltigeEingabeException("Bitte ein Jahr zwischen " + ERSTES_JAHR + " und " + letztesJahr
                + " angeben.");
    }

    static BigDecimal beitrag(String roh) {
        return betrag(roh, MAX_BEITRAG, BEITRAG_MELDUNG);
    }

    static BigDecimal lohnsumme(String roh) {
        return betrag(roh, MAX_LOHNSUMME, LOHNSUMME_MELDUNG);
    }

    private static BigDecimal betrag(String roh, BigDecimal max, String meldung) {
        String text = roh == null ? "" : roh.strip();
        if (!BETRAG.matcher(text).matches()) {
            throw new UngueltigeEingabeException(meldung);
        }
        BigDecimal betrag = new BigDecimal(text).setScale(2, RoundingMode.HALF_UP);
        if (betrag.signum() <= 0 || betrag.compareTo(max) > 0) {
            throw new UngueltigeEingabeException(meldung);
        }
        return betrag;
    }
}
