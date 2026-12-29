package org.example.kalkulationsprogramm.service.scan;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.example.kalkulationsprogramm.util.suche.EmailSuchNormalisierung;

/**
 * Wie ähnlich zwei Lieferantennamen sind: Groß-/Kleinschreibung, Umlaute, Satzzeichen, Leerzeichen und die Rechtsform
 * zählen nicht. Nur für Vorschläge. Automatisch zugeordnet wird weiter nur bei gleichem Namen, sonst landete ein
 * Lieferschein still beim falschen Lieferanten.
 */
final class LieferantNamensvergleich {

    static final int GLEICH = 100;

    private static final int ENTHALTEN = 80;
    /** Ab so viel gleichen Zeichen gilt ein Name als Lesefehler desselben Namens. */
    private static final double MIN_ZEICHEN_GLEICH = 0.85;
    private static final int MIN_LAENGE = 4;
    /** Lieferantennamen haben höchstens 255 Zeichen; so bleibt der Vergleich auch bei Unsinn aus der KI billig. */
    private static final int MAX_LAENGE = 255;
    private static final Pattern TRENNER = Pattern.compile("[^a-z0-9]++");
    private static final Set<String> RECHTSFORM = Set.of("gmbh", "ggmbh", "mbh", "co", "kg", "kgaa", "ag", "ohg", "gbr",
            "ug", "haftungsbeschrankt", "ek", "e", "k", "eg", "ev", "v", "se", "inh", "und");

    private LieferantNamensvergleich() {
    }

    /** 0 = kein Vorschlag, 100 = derselbe Name bis auf Schreibweise und Rechtsform. */
    static int punkte(String gelesen, String stammdaten) {
        List<String> a = kern(gelesen);
        List<String> b = kern(stammdaten);
        String einsA = String.join("", a);
        String einsB = String.join("", b);
        if (einsA.isEmpty() || einsB.isEmpty()) {
            return 0;
        }
        if (einsA.equals(einsB)) {
            return GLEICH;
        }
        int kurz = Math.min(einsA.length(), einsB.length());
        int lang = Math.max(einsA.length(), einsB.length());
        if (kurz < MIN_LAENGE) {
            return 0;
        }
        if (a.containsAll(b) || b.containsAll(a)) {
            return ENTHALTEN + 19 * kurz / lang;
        }
        if ((double) kurz / lang < MIN_ZEICHEN_GLEICH) {
            return 0;
        }
        double gleich = 1.0 - (double) abstand(einsA, einsB) / lang;
        return gleich >= MIN_ZEICHEN_GLEICH ? (int) (gleich * ENTHALTEN) : 0;
    }

    private static List<String> kern(String name) {
        String begrenzt = name != null && name.length() > MAX_LAENGE ? name.substring(0, MAX_LAENGE) : name;
        return Arrays.stream(TRENNER.split(EmailSuchNormalisierung.normalisiere(begrenzt)))
                .filter(wort -> !wort.isEmpty() && !RECHTSFORM.contains(wort))
                .toList();
    }

    /** Levenshtein-Abstand: so viele Zeichen müsste man ändern, einfügen oder löschen. */
    private static int abstand(String a, String b) {
        int[] vorige = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            vorige[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            int[] zeile = new int[b.length() + 1];
            zeile[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int ersetzen = vorige[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                zeile[j] = Math.min(ersetzen, Math.min(vorige[j], zeile[j - 1]) + 1);
            }
            vorige = zeile;
        }
        return vorige[b.length()];
    }
}
