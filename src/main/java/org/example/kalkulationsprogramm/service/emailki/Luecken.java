package org.example.kalkulationsprogramm.service.emailki;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Sichtbare Lücken für Angaben, die die KI nicht kennt: immer „[… eintragen]“, damit das Frontend sie findet. */
final class Luecken {

    private static final Pattern KLAMMER = Pattern.compile("(?<!\\[)\\[([^\\[\\]<>]{1,40})](?!])");
    private static final String ENDUNG = " eintragen";

    private Luecken() {
    }

    /** @param quelle Material des Nutzers; Klammern, die dort schon stehen, bleiben */
    static String vereinheitlicht(String mail, String quelle) {
        return KLAMMER.matcher(mail).replaceAll(treffer -> Matcher.quoteReplacement(
                treffer.group(1).endsWith(ENDUNG) || quelle.contains(treffer.group()) ? treffer.group() : "[" + treffer.group(1).strip() + ENDUNG + "]"));
    }
}
