package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.util.KontaktMuster;

import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Findet Adressen, Nummern und Links nach Muster, auch wenn sie in keinen Stammdaten stehen. Namen sucht
 * {@link Namenssuche}. Termine, Maße und Preise treffen die Muster bewusst nicht.
 */
final class Angabensuche {

    static final int GROSS_KLEIN_EGAL = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    static final Pattern MAIL = Pattern.compile(KontaktMuster.MAILADRESSE);

    private static final String DAVOR = "(?<![\\p{L}\\p{N}_])";
    private static final Pattern LINK = Pattern.compile("(?<![\\p{L}\\p{N}])(?:https?://|www\\.)[^\\s<>\"']++", GROSS_KLEIN_EGAL);
    private static final Pattern DOMAIN = Pattern.compile("(?<![\\p{L}\\p{N}@._/-])(?:[\\p{L}\\p{N}-]{2,63}+\\.){1,3}"
            + "(?:de|com|net|org|eu|at|ch|info)(?![\\p{L}\\p{N}@-])", GROSS_KLEIN_EGAL);
    private static final Pattern SATZZEICHEN_AM_ENDE = Pattern.compile("[.,;:!?)\\]]++$");
    private static final Pattern IBAN = Pattern.compile(KontaktMuster.IBAN);
    private static final Pattern USTID = Pattern.compile(DAVOR + "(?:DE[ ]?\\d{9}|ATU[ ]?\\d{8})(?!\\d)");
    private static final Pattern BELEG = Pattern.compile(DAVOR + "(?:\\p{Lu}{1,5}-(?:\\d{4}[-/])?\\d{3,12}+(?:[-/]\\d{1,12}+)*+|\\d{4}/\\d{1,2}/\\d{3,12}+)");
    private static final Pattern BELEG_NACH_WORT = Pattern.compile("(?:rechnung|angebot|auftrag|projekt|anfrage|kunden|beleg|bestell|lieferschein|vorgang)"
            + "(?:s|en)?-?(?:nummer|[ ]?nr\\.?)[ ]?:?[ ]?([\\p{L}\\p{N}][\\p{L}\\p{N}/-]{2,30}+)", GROSS_KLEIN_EGAL);
    /** Beginnt mit + oder 0 und hat mindestens sieben Ziffern; „05.01.2027“ ist ein Datum. */
    private static final Pattern TELEFON = Pattern.compile("(?<![\\p{L}\\p{N}_.,/-])(?!\\d{1,2}\\.[ ]?\\d{1,2}\\.)(?:\\+\\d|0\\d)"
            + "(?:[ \\u00A0()/.\\u2010-\\u2015-]{0,3}+\\d){5,}+");
    private static final String KEINE_EINHEIT = "(?![\\p{N}.,]\\p{N}|\\p{N}|[ ]?(?:m|cm|mm|qm|m²|x|Stück|Uhr|€|Euro)(?![\\p{L}\\p{N}]))";
    private static final Pattern STRASSE = Pattern.compile(DAVOR + "(?:\\p{Lu}[\\p{L}-]{1,40}+[ ](?:Straße|Strasse|Str\\.|Weg|Platz|Allee|Ring|Gasse)"
            + "|\\p{Lu}[\\p{L}-]{1,40}?(?:straße|strasse|str\\.|weg|gasse|platz|allee|ring|damm|ufer|steig|graben|chaussee|promenade))"
            + "[ \\u00A0]\\d{1,4}+" + KEINE_EINHEIT + "(?:[ ]?[a-h](?![\\p{L}\\p{N}]))?+");
    private static final Pattern PLZ_ORT = Pattern.compile("(?<![\\p{L}\\p{N}_.,])(\\d{5})[ \\u00A0]"
            + "(?!Euro|EUR|Stück|Liter|Meter|Kilo|Uhr|Teile|Schrauben)"
            + "((?:Bad[ ]|Sankt[ ]|St\\.[ ])?+\\p{Lu}[\\p{L}-]{2,40}+(?:[ ](?:am|an[ ]der|ob[ ]der)[ ]"
            + "(?!\\p{L}{2,8}tag|Mittwoch|Januar|Februar|März|April|Mai|Ju[nl]i|August|\\p{L}{3,5}ember|Oktober)\\p{Lu}\\p{L}{2,30}+)?+)");
    private static final Pattern VORGANG = Pattern.compile("^Projekt/Anfrage:[ ]?+([^\\n]{1,300}+)", Pattern.MULTILINE);

    private Angabensuche() {
    }

    static void suche(String text, Angabensammler ziel) {
        jede(LINK, text, m -> ziel.link(SATZZEICHEN_AM_ENDE.matcher(m.group()).replaceFirst("")));
        jede(MAIL, text, m -> ziel.mail(m.group()));
        jede(DOMAIN, text, m -> ziel.link(m.group()));
        jede(IBAN, text, m -> ziel.iban(m.group()));
        jede(USTID, text, m -> ziel.ustId(m.group()));
        jede(BELEG, text, m -> ziel.nummer(m.group()));
        jede(BELEG_NACH_WORT, text, m -> ziel.nummer(m.group(1)));
        jede(TELEFON, text, m -> ziel.telefon(m.group()));
        jede(STRASSE, text, m -> ziel.strasse(m.group()));
        jede(PLZ_ORT, text, m -> ziel.ort(m.group(1), m.group(2)));
        jede(VORGANG, text, m -> ziel.bauvorhaben(m.group(1)));
    }

    static void jede(Pattern muster, String text, Consumer<Matcher> aktion) {
        Matcher treffer = muster.matcher(text);
        while (treffer.find()) {
            aktion.accept(treffer);
        }
    }
}
