package org.example.kalkulationsprogramm.service.textbezug;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Steht vor einer Nummer ausdrücklich, dass sie einen Auftrag, Lieferschein oder eine Bestellung meint?
 * Kurze reine Zahlen („70001“) sind sonst nicht von Postleitzahl, Menge oder Artikelnummer zu
 * unterscheiden. Gelesen wird rückwärts in derselben Zeile, auch durch eine Aufzählung hindurch:
 * „Lieferscheine 70001 vom 01.07.2026, 70002 und 70003“. Beginnt die Zeile mit der Nummer, zählt die
 * Zeile direkt darüber, wenn sie nur aus genau einer solchen Beschriftung besteht.
 */
final class AuftragsBeschriftung {

    private static final Set<String> WOERTER = Set.of("auftrag", "auftrags", "aufträge", "auftraege",
            "auftragsbestätigung", "auftragsbestätigungs", "auftragsbestätigungen", "auftragsbestaetigung",
            "auftragsbestaetigungs", "lieferschein", "lieferscheins", "lieferscheine", "ls", "bestellung",
            "bestellungs", "bestellungen", "bestell", "best", "kommission", "kommissions", "komm", "vorgang",
            "vorgangs", "order");
    /** „AB 70001“ ist eine Auftragsbestätigung, „Preis ab 12345“ nicht. */
    private static final String AB = "ab";
    private static final Set<String> VOR_AB = Set.of("ihre", "unsere", "zur", "laut", "lt", "gemäß", "gem", "siehe");
    private static final Set<String> FUELLWOERTER = Set.of("lautet", "lauten", "ist", "vom", "v", "am",
            "bestätigung", "bestaetigung");
    private static final Set<String> UND = Set.of("und", "u", "sowie", "bzw");
    /** So darf es nach einem Glied einer Aufzählung weitergehen. */
    private static final Set<String> NACH_GLIED = Set.of("und", "u", "sowie", "bzw", "vom", "v");
    private static final Set<String> NEBEN_BESCHRIFTUNG = Set.of("ihr", "ihre", "unser", "unsere", "datum");
    private static final Set<String> EINHEITEN = Set.of("stück", "stueck", "stk", "st", "kg", "g", "to", "t", "m",
            "mm", "cm", "km", "qm", "lfm", "l", "std", "h", "stunden", "tage", "x", "teile");
    /** Längere Aufzählungen werden nicht zurückverfolgt. */
    private static final int MAX_ZEICHEN_DAVOR = 300;
    private static final Pattern DATUM = Pattern.compile("\\d{1,2}\\.\\d{1,2}\\.(?:\\d{4}|\\d{2})");

    private enum Art {
        WORT, NUMMER, DATUM, TRENNER
    }

    private record Teil(Art art, String text) {
    }

    private AuftragsBeschriftung() {
    }

    static boolean istWort(String wort) {
        return WOERTER.contains(wort);
    }

    /**
     * @param text kleingeschriebener Text
     * @param von  Beginn der Nummer
     * @param bis  Position hinter der Nummer
     */
    static boolean stehtVor(String text, int von, int bis) {
        int anfang = NummernBeschriftung.zeilenanfang(text, von, MAX_ZEICHEN_DAVOR);
        List<Teil> teile = teile(text.substring(anfang, von));
        boolean aufzaehlung = false;
        int i = ohneFuellung(teile, teile.size() - 1);
        while (i >= 0 && teile.get(i).art() == Art.TRENNER) {
            i = ohneFuellung(teile, i - 1);
            if (i >= 0 && teile.get(i).art() == Art.NUMMER) {
                aufzaehlung = true;
                i = ohneFuellung(teile, i - 1);
            }
        }
        if (i < 0) {
            return anfang > 0 && NummernBeschriftung.istZeilenumbruch(text.charAt(anfang - 1))
                    && nurEineBeschriftung(NummernBeschriftung.zeileDarueber(text, anfang))
                    && endetGlied(text, bis);
        }
        return meintAuftrag(teile, i) && (aufzaehlung ? endetGlied(text, bis) : !EINHEITEN.contains(wortAb(text, bis)));
    }

    private static boolean meintAuftrag(List<Teil> teile, int i) {
        if (teile.get(i).art() != Art.WORT) {
            return false;
        }
        String wort = NummernBeschriftung.ohneEndung(teile.get(i).text());
        boolean mitZusatz = i + 1 < teile.size() && NummernBeschriftung.istZusatz(teile.get(i + 1).text());
        if (!istWort(wort) && !(AB.equals(wort) && (mitZusatz || i == 0
                || teile.get(i - 1).art() == Art.TRENNER || VOR_AB.contains(teile.get(i - 1).text())))) {
            return false;
        }
        // „Kunden-Nr./Auftrag: 10077 / 70001“: unklar, welche Zahl den Auftrag meint
        int davor = i > 0 && teile.get(i - 1).art() == Art.TRENNER ? ohneFuellung(teile, i - 2) : -1;
        return davor < 0 || teile.get(davor).art() != Art.WORT
                || !NummernBeschriftung.istAndereBeschriftung(teile.get(davor).text());
    }

    /** „Ihre Auftrags-Nr.:“ oder „Auftrag  Datum“, aber weder zwei Beschriftungen noch ein ganzer Satz. */
    private static boolean nurEineBeschriftung(String zeile) {
        int beschriftungen = 0;
        for (Teil teil : teile(zeile)) {
            String wort = NummernBeschriftung.ohneEndung(teil.text());
            if (teil.art() == Art.WORT && (istWort(wort) || AB.equals(wort))) {
                beschriftungen++;
            } else if (teil.art() == Art.NUMMER || teil.art() == Art.DATUM || (teil.art() == Art.WORT
                    && !istFuellung(teil) && !NEBEN_BESCHRIFTUNG.contains(teil.text()))) {
                return false;
            }
        }
        return beschriftungen == 1;
    }

    /** „Lieferschein 70001, 97070 Würzburg“: Folgt ein anderes Wort oder eine Zahl, ist es kein Glied mehr. */
    private static boolean endetGlied(String text, int bis) {
        int i = hinterLeerzeichen(text, bis);
        if (i >= text.length() || !Character.isLetterOrDigit(text.charAt(i))) {
            return true;
        }
        return NACH_GLIED.contains(wortAb(text, i)) || DATUM.matcher(text).region(i, text.length()).lookingAt();
    }

    private static String wortAb(String text, int pos) {
        int von = hinterLeerzeichen(text, pos);
        int bis = von;
        while (bis < text.length() && Character.isLetter(text.charAt(bis))) {
            bis++;
        }
        return text.substring(von, bis);
    }

    private static int hinterLeerzeichen(String text, int pos) {
        int i = pos;
        while (i < text.length() && Suchmuster.istLeerzeichen(text.charAt(i))) {
            i++;
        }
        return i;
    }

    private static int ohneFuellung(List<Teil> teile, int ab) {
        int i = ab;
        while (i >= 0 && istFuellung(teile.get(i))) {
            i--;
        }
        return i;
    }

    private static boolean istFuellung(Teil teil) {
        return teil.art() == Art.DATUM || (teil.art() == Art.WORT
                && (NummernBeschriftung.istZusatz(teil.text()) || FUELLWOERTER.contains(teil.text())));
    }

    /** Wörter, Nummern, Datumsangaben und Trenner einer Zeile in Lesereihenfolge. */
    private static List<Teil> teile(String zeile) {
        List<Teil> teile = new ArrayList<>();
        int i = 0;
        while (i < zeile.length()) {
            char c = zeile.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                int bis = i + 1;
                while (bis < zeile.length() && gehoertDazu(zeile, bis)) {
                    bis++;
                }
                zerlege(zeile.substring(i, bis), teile);
                i = bis;
                continue;
            }
            if (c == ',' || c == ';' || c == '/' || c == '+' || c == '&') {
                teile.add(new Teil(Art.TRENNER, String.valueOf(c)));
            }
            i++;
        }
        return teile;
    }

    private static boolean gehoertDazu(String zeile, int pos) {
        char c = zeile.charAt(pos);
        return Character.isLetterOrDigit(c) || (c != '/' && Suchmuster.istVerbinder(c)
                && pos + 1 < zeile.length() && Character.isLetterOrDigit(zeile.charAt(pos + 1)));
    }

    /** „auftrags-nr.70001“ sind zwei Wörter und eine Nummer, „au-70001“ ist eine Nummer. */
    private static void zerlege(String stueck, List<Teil> teile) {
        int von = 0;
        while (von < stueck.length()) {
            int bis = von;
            while (bis < stueck.length() && Character.isLetter(stueck.charAt(bis))) {
                bis++;
            }
            String wort = stueck.substring(von, bis);
            boolean wortEndet = bis == stueck.length() || !Character.isDigit(stueck.charAt(bis));
            if (wort.isEmpty() || !wortEndet || (hatZiffer(stueck, bis) && !istWort(wort) && !AB.equals(wort)
                    && !NummernBeschriftung.istZusatz(wort))) {
                String rest = stueck.substring(von);
                teile.add(new Teil(DATUM.matcher(rest).matches() ? Art.DATUM : Art.NUMMER, rest));
                return;
            }
            teile.add(new Teil(UND.contains(wort) ? Art.TRENNER : Art.WORT, wort));
            von = bis + 1;
        }
    }

    private static boolean hatZiffer(String text, int ab) {
        return text.chars().skip(ab).anyMatch(Character::isDigit);
    }
}
