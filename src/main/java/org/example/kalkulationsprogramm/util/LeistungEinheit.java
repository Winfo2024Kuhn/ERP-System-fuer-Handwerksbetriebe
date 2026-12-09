package org.example.kalkulationsprogramm.util;

import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;

/**
 * Die frei eingegebene Einheit einer Leistung („Std“, „km“, „psch“, „Sack“): bereinigen,
 * Länge prüfen und Vorgabe bestimmen. Rein, ohne Spring – genutzt beim Schreiben
 * ({@code LeistungService}) und beim Lesen ({@code LeistungMapper}).
 *
 * <p>Alte Enum-Namen ({@code LAUFENDE_METER} …) werden zur Kurzform der
 * {@link Verrechnungseinheit}: Sie kommen aus noch offenen alten Browser-Tabs und aus
 * SQL-Skripten, die nach der Migration V463 Leistungen einspielen.</p>
 */
public final class LeistungEinheit {

    /** Länge der Spalte {@code leistung.einheit} (VARCHAR(20), V463), in Zeichen. */
    public static final int MAX_LAENGE = 20;

    /** Gilt, wenn weder Einheit noch Ordner-Einheit da ist. */
    public static final String STANDARD = Verrechnungseinheit.STUECK.kurzform();

    private static final Pattern LEERRAUM = Pattern.compile("[\\s\\p{Z}]++");
    /**
     * Steuerzeichen ({@code \p{Cc}}) und unsichtbare Formatzeichen ({@code \p{Cf}}). Letztere
     * umfassen auch Null-Breite-Zeichen wie ZWSP, ZWJ (U+200D) und ZWNJ (U+200C): In einer
     * Einheit wie „Std“ haben sie nichts zu suchen und würden nur gleich aussehende Einheiten
     * unterscheidbar machen.
     */
    private static final Pattern STEUERZEICHEN = Pattern.compile("[\\p{Cc}\\p{Cf}]++");
    private static final Pattern MEHRERE_LEERZEICHEN = Pattern.compile(" {2,}+");

    private LeistungEinheit() {
    }

    /**
     * Trimmt, fasst Leerraum zu einem Leerzeichen zusammen, entfernt Steuerzeichen und macht
     * aus alten Enum-Namen die Kurzform.
     *
     * @return bereinigte Einheit oder {@code null}, wenn nichts übrig bleibt
     */
    public static String bereinige(String eingabe) {
        if (eingabe == null) {
            return null;
        }
        String text = LEERRAUM.matcher(eingabe).replaceAll(" ");
        text = STEUERZEICHEN.matcher(text).replaceAll("");
        text = MEHRERE_LEERZEICHEN.matcher(text).replaceAll(" ").strip();
        if (text.isEmpty()) {
            return null;
        }
        for (Verrechnungseinheit alt : Verrechnungseinheit.values()) {
            if (alt.name().equalsIgnoreCase(text)) {
                return alt.kurzform();
            }
        }
        return text;
    }

    /** Länger als {@link #MAX_LAENGE} Zeichen (gezählt wie PostgreSQL, also Zeichen statt UTF-16-Einheiten)? */
    public static boolean istZuLang(String einheit) {
        return einheit != null && einheit.codePointCount(0, einheit.length()) > MAX_LAENGE;
    }

    /** Vorgabe ohne eigene Einheit: Kurzform der Ordner-Einheit, sonst {@link #STANDARD}. */
    public static String ersatzFuer(Verrechnungseinheit ordnerEinheit) {
        return ordnerEinheit != null ? ordnerEinheit.kurzform() : STANDARD;
    }

    /** Einheit für die Anzeige: bereinigt, nie {@code null}. */
    public static String zurAnzeige(String gespeichert) {
        String einheit = bereinige(gespeichert);
        return einheit != null ? einheit : STANDARD;
    }
}
