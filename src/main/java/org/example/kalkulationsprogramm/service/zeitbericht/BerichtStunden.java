package org.example.kalkulationsprogramm.service.zeitbericht;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Stundenwerte im Mitarbeiter-Bericht: intern und im Druck auf Hundertstel (zwei Nachkommastellen) – genau wie
 * {@code anzahl_in_stunden} der Buchungen. So ergeben die gedruckten Zeilen exakt die gedruckten Summen.
 */
public final class BerichtStunden {

    /**
     * Minuszeichen im Druck. Bewusst der normale Bindestrich: Die PDF-Schrift (Open Sans) hat kein
     * typografisches Minus (U+2212), OpenPDF würde es stillschweigend weglassen.
     */
    static final String MINUS = "-";

    private BerichtStunden() {
    }

    /** Eingangswert auf Hundertstel; {@code null} wird 0,00. */
    public static BigDecimal hundertstel(BigDecimal wert) {
        return (wert == null ? BigDecimal.ZERO : wert).setScale(2, RoundingMode.HALF_UP);
    }

    /** „8,88“, „-7,00“, „1.234,50“; {@code null} ergibt einen leeren Text. */
    public static String text(BigDecimal wert) {
        if (wert == null) {
            return "";
        }
        BigDecimal gerundet = hundertstel(wert);
        String betrag = format().format(gerundet.abs());
        return gerundet.signum() < 0 ? "-" + betrag : betrag;
    }

    /**
     * Plus/Minus und Stundenkonto immer mit Vorzeichen: „+1,90“, „-7,00“,
     * Null ohne Vorzeichen „0,00“.
     */
    public static String mitVorzeichen(BigDecimal wert) {
        if (wert == null) {
            return "";
        }
        BigDecimal gerundet = hundertstel(wert);
        String betrag = format().format(gerundet.abs());
        return vorzeichen(gerundet.signum()) + betrag;
    }

    /** „+“, „-“ oder nichts – gemeinsam für Stunden und Urlaubstage. */
    static String vorzeichen(int signum) {
        if (signum > 0) {
            return "+";
        }
        return signum < 0 ? MINUS : "";
    }

    /** Leer bei 0, sonst {@link #text} – damit die Tagesliste ruhig bleibt. */
    public static String leerBeiNull(BigDecimal wert) {
        return wert == null || hundertstel(wert).signum() == 0 ? "" : text(wert);
    }

    private static DecimalFormat format() {
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY));
    }
}
