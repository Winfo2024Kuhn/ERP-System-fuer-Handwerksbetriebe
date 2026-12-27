package org.example.kalkulationsprogramm.service.emailki;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ob ein Punkt des Nutzers etwas verneint und ob die Mail der KI das noch sagt. Floskeln („kein Problem“) und Bitten
 * („Können Sie nicht am Dienstag?“) verneinen nichts. Statt „nicht“ zählt auch eine Umschreibung („noch offen“, „ab 9 Uhr“),
 * aber nur eine, die nicht schon im Punkt stand: Aus „geht leider nicht“ darf nicht „geht leider“ werden.
 */
final class Verneinung {

    private static final int EGAL = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern FLOSKEL = Pattern.compile("(?<!\\p{L})(?:(?:gar\\h)?kein(?:e|en)?\\h(?:problem|thema|stress|ursache|frage|sorge|ding)(?:e|en)?"
            + "|ohne\\h(?:problem|weitere)(?:e|s)?|nicht\\h(?:zu\\h)?vergessen|(?:vergiss|vergesst|vergessen\\hsie)\\h(?:\\p{L}+\\h){0,4}nicht|nicht\\h(?:nur|zuletzt|wahr)|nichts\\hzu\\hdanken|(?:warum|wieso)\\hnicht|oder\\hnicht)(?!\\p{L})", EGAL);
    private static final String VERNEINT = "(?<!\\p{L})(?:nicht|kein(?:e[mnrs]?)?)(?!\\p{L})";
    /** „Können Sie nicht …?“; ohne Fragezeichen nur, wenn „nicht“ direkt folgt und kein Nebensatz kommt. */
    private static final Pattern BITTE = Pattern.compile("^\\h*+(?:(?:und|oder|aber|bitte)\\h)?(?:"
            + "(?:können|könnten|möchten|wollen|würden|hätten|haben)\\h(?:sie|wir)|(?:könnt|könntet|wollt|möchtet|würdet|hättet|habt)\\hihr"
            + "|(?:kannst|könntest|willst|möchtest|würdest|hättest|hast)\\hdu)(?:[^?.!]*?" + VERNEINT + "(?=[^?.!]*+\\?)|\\h" + VERNEINT + "(?=[^,?.!]*+[.!]?\\h*+$))"
            + "|^\\h*+(?:wäre|ginge|könnte|sollte|ist|geht|kann)\\h(?:es|das|man|da)\\h[^?.!]*?" + VERNEINT + "(?=[^?.!]*+\\?)", EGAL);

    private static final Pattern UMSCHRIEBEN = Pattern.compile("(?<!\\p{L})(?:leider|verhinder|statt(?!find)|erst(?!ell)|abs?sag|abgesagt|entf[aä]ll|nur(?!\\p{L})"
            + "|unm[oö]glich|ausschlie[sß]|au[sß]er(?!dem)|verzicht|offen(?!\\p{L})|ausstehend|aussteh|verschieb|verschoben|verschob|verleg(?:en|t)(?!\\p{L})|sobald"
            + "|ausverkauf|ausgebucht|vergriffen|belegt(?!\\p{L})|fehl(?:t|en|te|ten|end\\p{L}*+)(?!\\p{L})|ausfall|ausfäll|verz[oö]ger|storn|ablehn|abgelehnt"
            + "|vermeid|verboten|untersag|unterlass|weglass|weggelassen|lediglich|zuz[uü]glich|zzgl|netto|niemand|nirgend|bedauer)", EGAL);
    private static final Pattern NICHT_VOR = Pattern.compile("(?:nicht|keinesfalls)\\h(?:\\p{L}+\\h){0,2}(?:vor|früher)(?!\\p{L})", EGAL);
    private static final Pattern AB = Pattern.compile("(?<!\\p{L})(?:ab|frühestens|erst|nach)(?!\\p{L})", EGAL);
    private static final Pattern NICHT_NACH = Pattern.compile("(?:nicht|keinesfalls)\\h(?:\\p{L}+\\h){0,2}(?:nach|später)(?!\\p{L})", EGAL);
    private static final Pattern BIS = Pattern.compile("(?<!\\p{L})(?:bis|spätestens|vor)(?!\\p{L})", EGAL);
    private static final int MIN_STAMM = 4;

    private Verneinung() {
    }

    static boolean verlangt(String punkt) {
        return new Wortabgleich(ohneFloskeln(punkt)).verneint();
    }

    /** Der Text ohne Wendungen, deren „nicht“ oder „kein“ nichts verneint. */
    static String ohneFloskeln(String text) {
        String rest = FLOSKEL.matcher(text).replaceAll(" ");
        Matcher bitte = BITTE.matcher(rest);
        return bitte.find() ? rest.substring(bitte.end()) : rest;
    }

    /** @param text was die Mail zu diesem Punkt sagt */
    static boolean erhalten(String punkt, String text) {
        String rest = ohneFloskeln(text);
        Wortabgleich woerter = new Wortabgleich(rest);
        return !verlangt(punkt) || woerter.verneint() || umschrieben(punkt, rest) || mitVorOderNachsilbe(punkt, woerter)
                || NICHT_VOR.matcher(punkt).find() && AB.matcher(rest).find()
                || NICHT_NACH.matcher(punkt).find() && BIS.matcher(rest).find();
    }

    private static boolean umschrieben(String punkt, String text) {
        List<String> schonDa = UMSCHRIEBEN.matcher(punkt).results().map(t -> t.group().toLowerCase(Locale.ROOT)).toList();
        return UMSCHRIEBEN.matcher(text).results().anyMatch(t -> !schonDa.contains(t.group().toLowerCase(Locale.ROOT)));
    }

    /** „nicht vollständig“ wird „unvollständig“, „keine Kosten“ wird „kostenlos“. */
    private static boolean mitVorOderNachsilbe(String punkt, Wortabgleich text) {
        Wortabgleich gesagt = new Wortabgleich(punkt);
        return text.alle().stream().anyMatch(wort -> stamm(wort, gesagt));
    }

    private static boolean stamm(String wort, Wortabgleich gesagt) {
        String ohneUn = wort.startsWith("un") ? wort.substring(2) : "";
        String ohneLos = wort.endsWith("los") ? wort.substring(0, wort.length() - 3) : wort.endsWith("frei") ? wort.substring(0, wort.length() - 4) : "";
        return ohneUn.length() >= MIN_STAMM && gesagt.kommtVor(ohneUn) || ohneLos.length() >= MIN_STAMM && gesagt.kommtVor(ohneLos);
    }
}
