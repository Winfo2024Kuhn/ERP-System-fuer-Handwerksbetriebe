package org.example.kalkulationsprogramm.service.sammelueberweisung;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Schreibt Texte für SEPA-Dateien auf den erlaubten SEPA-Zeichensatz um (EPC: Buchstaben a–z/A–Z,
 * Ziffern, Leerzeichen und {@code / - ? : ( ) . , ' +}): Umlaute ä→ae, ß→ss, & → +, Akzente fallen
 * weg, alles andere wird Leerzeichen. Mehrfache Leerzeichen werden zusammengezogen, danach gekürzt.
 * Rein, ohne Spring.
 */
public final class SepaText {

    private static final Pattern AKZENTE = Pattern.compile("\\p{M}++");
    private static final Pattern NICHT_ERLAUBT = Pattern.compile("[^A-Za-z0-9/\\-?:().,'+ ]++");
    private static final Pattern LEERRAUM = Pattern.compile("\\s++");

    private SepaText() {
    }

    /**
     * @return bereinigter Text mit höchstens {@code maxLaenge} Zeichen, {@code null}, wenn nichts übrig bleibt
     */
    public static String bereinige(String roh, int maxLaenge) {
        if (roh == null) {
            return null;
        }
        String text = roh.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue")
                .replace("Ä", "Ae").replace("Ö", "Oe").replace("Ü", "Ue").replace("ß", "ss").replace("&", "+");
        text = AKZENTE.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        text = NICHT_ERLAUBT.matcher(text).replaceAll(" ");
        text = LEERRAUM.matcher(text).replaceAll(" ").strip();
        if (text.length() > maxLaenge) {
            text = text.substring(0, maxLaenge).strip();
        }
        return text.isEmpty() ? null : text;
    }
}
