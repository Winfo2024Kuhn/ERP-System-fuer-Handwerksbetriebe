package org.example.kalkulationsprogramm.service.textbezug;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Erkennt an der Beschriftung vor einer Nummer, dass sie keine Auftrags- oder Lieferscheinnummer ist:
 * „Kunden-Nr. 12345“, „USt-IdNr. DE 123456789“, „Telefon 0931 12345“. Rein, ohne Regex.
 */
final class NummernBeschriftung {

    /** Weiter zurück steht keine Beschriftung, die noch zur Nummer gehört. */
    static final int MAX_ZEICHEN_DAVOR = 60;

    /** Zusätze hinter dem eigentlichen Wort: „Kunden-<b>Nr.</b>“, „USt-<b>IdNr.</b>“. */
    private static final Set<String> ZUSAETZE = Set.of("nr", "no", "num", "nummer", "number", "id", "idnr",
            "ident", "identnr", "identnummer", "identifikationsnummer");
    private static final List<String> ENDUNGEN = List.of("identifikationsnummer", "nummern", "nummer", "idnr",
            "nr");
    /** „Ihre Kundennummer <b>lautet</b> 10077“ */
    private static final Set<String> FUELLWOERTER = Set.of("lautet", "lauten", "ist");
    private static final Set<String> LAENDER = Set.of("de", "at", "ch", "nl", "be", "fr", "it", "pl", "lu", "cz",
            "dk", "es");

    /** Die Nummer steht direkt hinter dem Wort. */
    private static final Set<String> DIREKT = Set.of("kunde", "kunden", "kd", "debitor", "debitoren", "lieferanten",
            "artikel", "art", "material", "ean", "gtin", "gln", "zolltarif", "charge", "chargen",
            "hrb", "hra", "handelsregister", "plz", "postfach",
            // eigene Nummernkreise: Rechnung 12345 und Auftrag 12345 sind verschiedene Belege
            "rechnung", "rechnungs", "gutschrift", "gutschrifts", "angebot", "angebots");

    /** Bei reinen Zahlen auch, wenn davor weitere Ziffern der gleichen Angabe stehen („Tel. 0931 12345“). */
    private static final Set<String> AUCH_MIT_ZIFFERN_DAZWISCHEN = Set.of("tel", "telefon", "fon", "phone", "telefax",
            "fax", "mobil", "mobile", "handy", "hotline", "iban", "bic", "swift", "konto", "kto", "bankkonto", "blz",
            "durchwahl", "dw", "bankleitzahl", "ust", "ustid", "umsatzsteuer", "steuer", "vat", "uid");
    /** „T 0931 12345“ ist ein Telefon, „5 t AU-12345“ nicht – gilt nur vor Ziffern. */
    private static final Set<String> KUERZEL_VOR_ZIFFERN = Set.of("t", "f");

    private NummernBeschriftung() {
    }

    /**
     * @param text  kleingeschriebener Text
     * @param start Beginn der Nummer
     */
    static boolean meintAndereNummer(String text, int start) {
        boolean vorZiffer = Character.isDigit(text.charAt(start));
        int anfang = zeilenanfang(text, start, MAX_ZEICHEN_DAVOR);
        List<String> woerter = woerter(text.substring(anfang, start));
        if (!woerter.isEmpty() || !vorZiffer) {
            return meintAndereNummer(woerter, vorZiffer);
        }
        // Die Zeile beginnt mit der Zahl: „Kunden-Nr.“ steht vielleicht darüber
        List<String> darueber = woerter(zeileDarueber(text, anfang));
        return darueber.stream().noneMatch(w -> istZahl(w) || AuftragsBeschriftung.istWort(ohneEndung(w)))
                && meintAndereNummer(darueber, true);
    }

    private static boolean meintAndereNummer(List<String> woerter, boolean vorZiffer) {
        int i = woerter.size() - 1;
        boolean ziffernDazwischen = false;
        while (i >= 0 && (istZahl(woerter.get(i)) || LAENDER.contains(woerter.get(i)))) {
            ziffernDazwischen |= istZahl(woerter.get(i));
            i--;
        }
        boolean mitZusatz = false;
        while (i >= 0 && (istZusatz(woerter.get(i)) || FUELLWOERTER.contains(woerter.get(i)))) {
            mitZusatz = true;
            i--;
        }
        if (i < 0) {
            return false;
        }
        String wort = ohneEndung(woerter.get(i));
        if (AUCH_MIT_ZIFFERN_DAZWISCHEN.contains(wort) || ("st".equals(wort) && mitZusatz)) {
            return !ziffernDazwischen || vorZiffer;
        }
        return (vorZiffer && KUERZEL_VOR_ZIFFERN.contains(wort)) || (!ziffernDazwischen && DIREKT.contains(wort));
    }

    /** Beschriftet dieses Wort allein schon eine andere Nummer („Kunden“, „Telefon“)? */
    static boolean istAndereBeschriftung(String wort) {
        String stamm = ohneEndung(wort);
        return DIREKT.contains(stamm) || AUCH_MIT_ZIFFERN_DAZWISCHEN.contains(stamm);
    }

    static boolean istZusatz(String wort) {
        return ZUSAETZE.contains(wort);
    }

    /** Beginn der Zeile, höchstens {@code maxZeichen} vor der Position. */
    static int zeilenanfang(String text, int pos, int maxZeichen) {
        int anfang = pos;
        while (anfang > 0 && pos - anfang < maxZeichen && !istZeilenumbruch(text.charAt(anfang - 1))) {
            anfang--;
        }
        return anfang;
    }

    /** Die Zeile direkt über der Zeile, die bei {@code anfang} beginnt; leer, wenn es keine gibt. */
    static String zeileDarueber(String text, int anfang) {
        if (anfang == 0 || !istZeilenumbruch(text.charAt(anfang - 1))) {
            return "";
        }
        int ende = anfang - 1;
        if (ende > 0 && text.charAt(ende) == '\n' && text.charAt(ende - 1) == '\r') {
            ende--;
        }
        return text.substring(zeilenanfang(text, ende, MAX_ZEICHEN_DAVOR), ende);
    }

    /** Wörter und Zahlen in Lesereihenfolge. */
    private static List<String> woerter(String zeile) {
        List<String> woerter = new ArrayList<>();
        int i = 0;
        while (i < zeile.length()) {
            int von = i;
            boolean zahl = Character.isDigit(zeile.charAt(i));
            while (i < zeile.length() && Character.isLetterOrDigit(zeile.charAt(i))
                    && Character.isDigit(zeile.charAt(i)) == zahl) {
                i++;
            }
            if (i > von) {
                woerter.add(zeile.substring(von, i));
            } else {
                i++;
            }
        }
        return woerter;
    }

    static String ohneEndung(String wort) {
        for (String endung : ENDUNGEN) {
            if (wort.length() > endung.length() && wort.endsWith(endung)) {
                return wort.substring(0, wort.length() - endung.length());
            }
        }
        return wort;
    }

    private static boolean istZahl(String wort) {
        return Character.isDigit(wort.charAt(0));
    }

    static boolean istZeilenumbruch(char c) {
        return c == '\n' || c == '\r' || c == '\f' || c == '\u2028';
    }
}
