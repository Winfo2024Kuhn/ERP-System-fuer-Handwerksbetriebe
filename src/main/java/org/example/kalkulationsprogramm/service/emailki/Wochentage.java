package org.example.kalkulationsprogramm.service.emailki;

import org.example.kalkulationsprogramm.service.emailki.pseudonym.Wortlisten;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Abgekürzte Wochentage („Mo“, „Do.“). Viele sind auch andere Wörter („so“, „Do it“, „Fr. Mustermann“, „Sa 2,5“ beim Strahlen).
 * Darum gibt es zwei Fragen: Könnte es der Tag sein (dann gilt er als vorhanden), und ist es sicher einer (dann muss er
 * in der Mail der KI wieder vorkommen)?
 */
final class Wochentage {

    static final String KURZ = "mo|di|mi|do|fr|sa|so";

    private static final Map<String, String> VOLL = Map.of("mo", "montag", "di", "dienstag", "mi", "mittwoch", "do", "donnerstag",
            "fr", "freitag", "sa", "samstag", "so", "sonntag");
    private static final Set<String> KURZE = VOLL.keySet();
    private static final int UMFELD = 24;
    private static final int EGAL = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String TAG = "(?<!\\p{L})(?:montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonnabend|sonntag|" + KURZ + ")";
    private static final String TAGESZEIT = "(?:früh|vormittags?|nachmittags?|mittags?|abends?|morgens?)(?!\\p{L})";

    private static final Pattern NACH_PRAEPOSITION = Pattern.compile("(?<!\\p{L})(?:am|ab|bis|vom|zum|seit|für|auf|erst|spätestens|nächste[nrs]?"
            + "|kommende[nr]?|diesen?|jeden|letzten)\\h{1,3}$", EGAL);
    private static final Pattern NACH_VERBINDUNG = Pattern.compile("(?:(?<!\\p{L})(?:oder|und)\\h{1,3}|" + TAG + "\\.?\\h?[/&+,\\u2010-\\u2015-]\\h?)$", EGAL);
    private static final Pattern NACH_HERR_FRAU = Pattern.compile("(?<!\\p{L})(?:Herrn?|Frau|Familie)\\h{1,3}$", EGAL);
    private static final Pattern VOR_TERMIN = Pattern.compile("^\\.?,?\\h{0,3}(?:\\d|(?:um|ab|gegen|bis|von)(?!\\p{L})|" + TAGESZEIT
            + "|(?:(?:und|oder)\\h{1,3}|[/&+\\u2010-\\u2015-]\\h?)" + TAG + "(?!\\p{L}))", EGAL);
    private static final Pattern VOR_TAGESZEIT = Pattern.compile("^\\.?\\h{1,3}" + TAGESZEIT, EGAL);
    private static final Pattern AM_SATZENDE = Pattern.compile("^\\h{0,3}(?:[.!?]|\\R|$)");
    /** „Fr. Mustermann“: ein Name oder Hauptwort, kein kleines Wort. */
    private static final Pattern VOR_NAME = Pattern.compile("^\\.?\\h{1,3}(?:\\p{Lu}|(?:dr|prof)\\.)");
    /** „Mo Montage“, „Do Aufmaß“, aber nicht „Di Mustermann“. */
    private static final Pattern VOR_HAUPTWORT = Pattern.compile("^\\.?\\h{1,3}(\\p{Lu}\\p{L}{1,20}+)(?!\\p{L})");
    private static final Pattern VOR_WORT = Pattern.compile("^\\.?\\h{1,3}\\p{L}");
    /** Reinheitsgrad beim Strahlen: Sa 1, Sa 2, Sa 2,5, Sa 2½, Sa 3. */
    private static final Pattern STRAHLGRAD = Pattern.compile("^\\h?(?:2(?:[.,]5|\\h?1/2|½)|[123])(?![\\d.:]|\\h?(?:Uhr|h(?!\\p{L})))", EGAL);
    private static final Pattern MITTEN_IM_SATZ = Pattern.compile("[\\p{L}\\p{N},/&+\\u2010-\\u2015-]\\h{0,3}$");

    /** „Tor ist Do fertig“: groß mitten im Satz, danach ein kleines Wort. Nicht „Do it yourself“. */
    private static final Pattern VOR_KLEINEM_WORT = Pattern.compile("^\\h{1,3}(?!it(?!\\p{L}))\\p{Ll}");
    private static final Set<String> GROSS_GESCHRIEBEN = Set.of("Mo", "Di", "Mi", "Do", "Fr", "Sa");

    private Wochentage() {
    }

    static String voll(String kurz) {
        return VOLL.get(kurz.toLowerCase(Locale.ROOT));
    }

    /** Steht ausgeschrieben, aber als Name: „Herr Sonntag“. */
    static boolean istName(String text, int start) {
        return NACH_HERR_FRAU.matcher(davor(text, start)).find();
    }

    /** {@code true}, wenn die Abkürzung an dieser Stelle sicher der Wochentag ist. */
    static boolean istEindeutig(String text, int start, int ende) {
        String wort = text.substring(start, ende);
        String davor = davor(text, start);
        String danach = text.substring(ende, Math.min(text.length(), ende + UMFELD));
        boolean nachPraeposition = NACH_PRAEPOSITION.matcher(davor).find();
        boolean vorHauptwort = VOR_HAUPTWORT.matcher(danach).results().anyMatch(t -> Wortlisten.keinNamenswort(t.group(1)))
                && Character.isUpperCase(wort.charAt(0));
        boolean ausgeschlossen = switch (wort.toLowerCase(Locale.ROOT)) {
            case "so" -> !wort.equals("So") || !MITTEN_IM_SATZ.matcher(davor).find();
            case "fr" -> !nachPraeposition && (VOR_NAME.matcher(danach).find() || wort.equals("fr") && VOR_WORT.matcher(danach).find())
                    && !VOR_TERMIN.matcher(danach).find() && !vorHauptwort;
            case "sa" -> STRAHLGRAD.matcher(danach).find();
            default -> false;
        };
        if (ausgeschlossen || NACH_HERR_FRAU.matcher(davor).find()) {
            return false;
        }
        boolean kommaDanach = danach.startsWith(",") && Character.isUpperCase(wort.charAt(0)) && !wort.equals("So");
        boolean grossImSatz = GROSS_GESCHRIEBEN.contains(wort) && MITTEN_IM_SATZ.matcher(davor).find() && VOR_KLEINEM_WORT.matcher(danach).find();
        return grossImSatz || nachPraeposition || vorHauptwort && !wort.equalsIgnoreCase("so") || NACH_VERBINDUNG.matcher(davor).find() || VOR_TERMIN.matcher(danach).find()
                || AM_SATZENDE.matcher(danach).find() || danach.startsWith(".") || kommaDanach;
    }

    /**
     * Beendet der Punkt nach „Mo“ den Satz? Nur mit großem Anfang danach und einem gewöhnlichen Wort davor („Wir kommen Do. Bitte …“),
     * nicht in „Mo. Aufmaß, Di. Montage“ oder „am Do. Nachmittag“.
     *
     * @param davor  Satz bis vor den Punkt, endet mit der Abkürzung
     * @param danach Text ab dem Punkt
     */
    static boolean endetSatz(String davor, String danach) {
        String vorDemTag = davor.substring(0, davor.length() - 2);
        String rest = danach.stripLeading();
        boolean neuerSatz = danach.length() > 1 && VOR_NAME.matcher(danach).find() && !VOR_TAGESZEIT.matcher(danach).find();
        return rest.length() <= 1 || neuerSatz && !vorDemTag.isBlank() && Character.isLetterOrDigit(vorDemTag.strip().charAt(vorDemTag.strip().length() - 1))
                && !NACH_PRAEPOSITION.matcher(vorDemTag).find() && !NACH_VERBINDUNG.matcher(vorDemTag).find();
    }

    static boolean istKurz(String wort) {
        return KURZE.contains(wort.toLowerCase(Locale.ROOT)) && !wort.equals("so");
    }

    private static String davor(String text, int start) {
        return text.substring(Math.max(0, start - UMFELD), start);
    }
}
