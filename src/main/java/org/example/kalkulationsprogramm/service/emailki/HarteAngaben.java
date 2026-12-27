package org.example.kalkulationsprogramm.service.emailki;

import org.example.kalkulationsprogramm.util.KontaktMuster;
import org.example.kalkulationsprogramm.util.suche.EmailSuchNormalisierung;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zahlen, Beträge, Datum, Uhrzeit, Wochentage, Nummern und Internetadressen eines Texts in vergleichbarer Form. „8 Uhr“
 * und „8:00 Uhr“, „5. Januar“ und „05.01.“ oder „zwei“ und „2“, „Mo“ und
 * „Montag“ gelten als gleich; jede andere Änderung fällt auf. Was mehrdeutig ist („So“, „15.1“, „um 1430“), wird in jeder
 * möglichen Bedeutung angenommen, aber nur verlangt, wenn es eindeutig eine Angabe ist.
 */
final class HarteAngaben {

    /** Je Monat die Anfänge, mit denen er abgekürzt wird. */
    private static final List<String> MONATE = List.of("jan", "feb", "mar|mrz", "apr", "mai", "jun", "jul", "aug", "sep", "okt", "nov", "dez");
    private static final Map<String, Integer> ZAHLWOERTER = Map.ofEntries(Map.entry("zwei", 2), Map.entry("drei", 3), Map.entry("vier", 4),
            Map.entry("funf", 5), Map.entry("sechs", 6), Map.entry("sieben", 7), Map.entry("acht", 8), Map.entry("neun", 9),
            Map.entry("zehn", 10), Map.entry("elf", 11), Map.entry("zwolf", 12));
    private static final String ZAHLWORT = "zwei|drei|vier|fünf|fuenf|sechs|sieben|acht|neun|zehn|elf|zwölf|zwoelf";
    private static final String MONAT = "januar|februar|märz|maerz|april|mai|juni|juli|august|september|oktober|november|dezember"
            + "|jan|feb|mär|mrz|apr|jun|jul|aug|sept|sep|okt|nov|dez";

    private static final Pattern ANGABE = Pattern.compile(
            "(?<link>(?:https?://|www\\.)[^\\s<>\"]++)"
            + "|(?<!\\d)(?<ij>\\d{4})-(?<im>\\d{2})-(?<it>\\d{2})(?!\\d)"
            + "|(?<![\\d.,])(?<tag>\\d{1,2})(?:\\.\\s?(?<mz>\\d{1,2})\\.|\\.?\\s?(?<mw>" + MONAT + ")(?!\\p{L})(?:\\.(?=\\s?\\d))?+)(?:\\s?(?<jahr>\\d{4}|\\d{2})(?!\\d|[.:,]\\d|\\s?+Uhr))?+"
            + "|(?<!\\p{L})(?<teil>halb|drei\\s?viertel|viertel\\s(?:vor|nach)|viertel)\\s(?:(?<th>\\d{1,2})(?!\\d)|(?<tw>" + ZAHLWORT + ")(?!\\p{L}))"
            + "|(?<!\\d)(?<h>\\d{1,2})(?::(?<min>\\d{2})(?!\\d)|\\.(?<minp>\\d{2})(?=\\s?+(?:Uhr|h)(?!\\p{L}))|(?=\\s?+Uhr(?!\\p{L})))(?:\\s?+Uhr)?+"
            // „7 Uhr 30.“, aber nicht „8 Uhr 10 Leute“
            + "(?:(?<=\\d\\s?Uhr)\\h(?<minu>[0-5]\\d)(?=\\h*+(?:[.,;!?](?!\\d)|\\R|$)))?+"
            + "|(?<!\\d)(?<nummer>(?:\\+\\d|0\\d)(?:[ \\u00A0()/.-]{0,3}+\\d){6,}+)"
            + "|(?<!\\d)(?<zahl>\\d{1,3}(?:\\.\\d{3})++(?!\\d)(?:,\\d++)?+|\\d++(?:[.,]\\d++)?+)"
            + "|(?<!\\p{L})(?<wort>" + ZAHLWORT + ")(?:mal)?(?!\\p{L})"
            + "|(?<!\\p{L})(?<ein>ein(?:e[mnrs]?|mal)?)(?!\\p{L})"
            + "|(?<!\\p{L})(?<wtag>montag(?!e)|dienstag|mittwoch|donnerstag|freitag|samstag|sonnabend|sonntag)"
            + "|(?<![\\p{L}\\p{N}@._])(?<kurz>" + Wochentage.KURZ + ")(?![\\p{L}\\p{N}@_])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern TAUSENDER = Pattern.compile("\\d{1,3}(?:\\.\\d{3})++(?:,\\d++)?+");
    private static final Pattern SATZZEICHEN_AM_ENDE = Pattern.compile("[.,;:!?)]++$");
    private static final Pattern KEINE_ZIFFER = Pattern.compile("\\D++");
    private static final int MAX_ZIFFERN = 30;
    private static final Pattern TAG_MONAT = Pattern.compile("(\\d{1,2})\\.(\\d{1,2})");
    private static final Pattern STUNDE_MINUTE = Pattern.compile("(\\d{1,2})[.]?(\\d{2})");
    private static final Pattern NUR_ZIFFERN = Pattern.compile("\\d++");
    private static final Pattern VOR_UHRZEIT = Pattern.compile("(?<!\\p{L})(?:um|ab|bis|gegen|von)\\h{1,3}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NACH_UHRZEIT = Pattern.compile("^\\h?(?:Uhr|h)(?!\\p{L})", Pattern.CASE_INSENSITIVE);
    /** „15.-17.1.“, „15./16.1.“, „15. und 16.1.“: Der erste Tag meint denselben Monat. */
    private static final Pattern TAG_DAVOR = Pattern.compile("(?<!\\d)(\\d{1,2})\\.?\\h?(?:[/+&\\u2010-\\u2015-]|und|oder|bis(?:\\hzum)?)\\h?$", Pattern.CASE_INSENSITIVE);
    private static final int UMFELD = 16;

    /** @param auch weitere Schlüssel, die dieselbe Angabe meinen können: „15.1“ ist eine Zahl oder der 15. Januar */
    record Angabe(String schluessel, List<String> auch, String original) {

        private Set<Character> arten() {
            Set<Character> arten = new HashSet<>(Set.of(schluessel.charAt(0)));
            auch.forEach(a -> arten.add(a.charAt(0)));
            return arten;
        }
    }

    private final List<Angabe> angaben = new ArrayList<>();
    private final Set<String> schluessel = new HashSet<>();
    private final String ziffern;
    private final String text;

    private HarteAngaben(String text) {
        this.text = text;
        this.ziffern = KEINE_ZIFFER.matcher(text).replaceAll("");
        Matcher treffer = ANGABE.matcher(text);
        while (treffer.find()) {
            lies(treffer);
        }
    }

    static HarteAngaben aus(String text) {
        return new HarteAngaben(text);
    }

    /** Angaben aus {@code vorher}, die hier fehlen, in der Schreibweise von dort. */
    List<String> fehlendeVon(HarteAngaben vorher) {
        return vorher.angaben.stream().filter(a -> !hat(a)).map(Angabe::original).distinct().toList();
    }

    /** Angaben des Punktes, die hier fehlen, während eine andere gleicher Art da ist (anderer Tag, andere Zahl). */
    List<Angabe> widersprochen(HarteAngaben punkt) {
        List<Angabe> fremde = angaben.stream().filter(da -> !punkt.hat(da)).toList();
        return punkt.angaben.stream().filter(a -> !hat(a))
                .filter(fehlt -> fremde.stream().anyMatch(da -> !Collections.disjoint(da.arten(), fehlt.arten()))).toList();
    }

    boolean hatEineVon(HarteAngaben punkt) {
        return punkt.angaben.stream().anyMatch(this::hat);
    }

    /** Keine Angabe, die verlangt wird. */
    boolean leer() {
        return angaben.isEmpty();
    }

    /** Der Text ohne Zahlen, Termine und Links. */
    static String ohneAngaben(String text) {
        return ANGABE.matcher(text).replaceAll(" ");
    }

    boolean hat(Angabe gesucht) {
        return hat(gesucht.schluessel()) || gesucht.auch().stream().anyMatch(schluessel::contains);
    }

    private boolean hat(String gesucht) {
        return schluessel.contains(gesucht)
                || gesucht.startsWith("P") && ziffern.contains(gesucht.substring(1))
                || gesucht.startsWith("L") && text.contains(gesucht.substring(1));
    }

    private void lies(Matcher m) {
        String original = m.group().strip();
        if (m.group("link") != null) {
            String link = SATZZEICHEN_AM_ENDE.matcher(m.group("link")).replaceFirst("");
            nimm("L" + link, link);
        } else if (m.group("ij") != null) {
            datum(zahl(m.group("it")), zahl(m.group("im")), m.group("ij"), original);
        } else if (m.group("tag") != null) {
            tagUndMonat(m, original);
        } else if (m.group("teil") != null) {
            int stunde = m.group("th") != null ? zahl(m.group("th")) : ZAHLWOERTER.get(klein(m.group("tw")));
            teilstunde(klein(m.group("teil")), stunde, original);
        } else if (m.group("h") != null) {
            String minuten = m.group("min") != null ? m.group("min") : m.group("minp") != null ? m.group("minp") : m.group("minu");
            uhrzeit(zahl(m.group("h")), minuten == null ? 0 : zahl(minuten), original);
        } else if (m.group("nummer") != null) {
            nimm("P" + KEINE_ZIFFER.matcher(original).replaceAll(""), original);
        } else if (m.group("zahl") != null) {
            nimmZahl(m.group("zahl"), original, bedeutungen(m));
        } else if (m.group("wort") != null) {
            nimmZahl(String.valueOf(ZAHLWOERTER.get(klein(m.group("wort")))), original, List.of());
        } else if (m.group("ein") != null) {
            schluessel.add("N1"); // „eine Woche“ erfüllt „1 Woche“, ist als Artikel aber selbst keine Pflichtangabe
        } else if (m.group("wtag") != null) {
            String tag = klein(m.group("wtag"));
            wochentag(tag.equals("sonnabend") ? "samstag" : tag, original, !Wochentage.istName(text, m.start()));
        } else {
            wochentag(Wochentage.voll(m.group("kurz")), original, Wochentage.istEindeutig(text, m.start(), m.end()));
        }
    }

    private void wochentag(String tag, String original, boolean verlangt) {
        if (verlangt) {
            nimm("W" + tag, original);
        } else {
            schluessel.add("W" + tag);
        }
    }

    private void tagUndMonat(Matcher m, String original) {
        int tag = zahl(m.group("tag"));
        int monat = m.group("mz") != null ? zahl(m.group("mz")) : monat(klein(m.group("mw")));
        if (!istDatum(tag, monat)) {
            // „um 15.30.“: Der zweite Punkt beendet nur den Satz.
            String zahl = m.group("tag") + "." + m.group("mz");
            nimmZahl(zahl, zahl, bedeutungen(zahl, false));
            return;
        }
        datum(tag, monat, m.group("jahr"), original);
        Matcher tagDavor = TAG_DAVOR.matcher(davor(m));
        if (tagDavor.find()) {
            schluessel.add("D" + zahl(tagDavor.group(1)) + "." + monat);
        }
    }

    private static int monat(String wort) {
        for (int i = 0; i < MONATE.size(); i++) {
            if (Arrays.stream(MONATE.get(i).split("\\|")).anyMatch(wort::startsWith)) {
                return i + 1;
            }
        }
        return 0;
    }

    private static boolean istDatum(int tag, int monat) {
        return tag >= 1 && tag <= 31 && monat >= 1 && monat <= 12;
    }

    private List<String> bedeutungen(Matcher m) {
        String danach = text.substring(m.end(), Math.min(text.length(), m.end() + UMFELD));
        return bedeutungen(m.group("zahl"), VOR_UHRZEIT.matcher(davor(m)).find() || NACH_UHRZEIT.matcher(danach).find());
    }

    /** Was die Zahl noch sein kann: „15.1“ ein Datum, „8.30“ und nach „um“ auch „1430“ oder „8“ eine Uhrzeit. */
    private static List<String> bedeutungen(String zahl, boolean beiUhrzeit) {
        List<String> alle = new ArrayList<>();
        Matcher datum = TAG_MONAT.matcher(zahl);
        if (datum.matches() && istDatum(zahl(datum.group(1)), zahl(datum.group(2)))) {
            alle.add("D" + zahl(datum.group(1)) + "." + zahl(datum.group(2)));
        }
        Matcher uhrzeit = STUNDE_MINUTE.matcher(zahl);
        if (uhrzeit.matches() && (beiUhrzeit || zahl.contains(".")) && zahl(uhrzeit.group(1)) <= 24 && zahl(uhrzeit.group(2)) < 60) {
            alle.add("T" + zahl(uhrzeit.group(1)) + ":" + zahl(uhrzeit.group(2)));
        }
        if (beiUhrzeit && zahl.length() <= 2 && NUR_ZIFFERN.matcher(zahl).matches()) {
            alle.add("T" + zahl(zahl) + ":0");
        }
        return alle;
    }

    private String davor(Matcher m) {
        return text.substring(Math.max(0, m.start() - UMFELD), m.start());
    }

    private void datum(int tag, int monat, String jahr, String original) {
        nimm("D" + tag + "." + monat, original);
        schluessel.add("N" + tag);
        if (jahr != null) {
            nimm("N" + (jahr.length() == 2 ? "20" + jahr : jahr), original);
        }
    }

    private void teilstunde(String teil, int stunde, String original) {
        int davor = stunde == 1 ? 12 : stunde - 1;
        switch (teil) {
            case "halb" -> uhrzeit(davor, 30, original);
            case "viertel nach" -> uhrzeit(stunde, 15, original);
            case "viertel" -> uhrzeit(davor, 15, original);
            default -> uhrzeit(davor, 45, original);
        }
    }

    private void uhrzeit(int stunde, int minute, String original) {
        nimm("T" + stunde + ":" + minute, original);
        if (minute == 0) {
            schluessel.add("N" + stunde);
        }
    }

    private void nimmZahl(String zahl, String original, List<String> auch) {
        if (zahl.length() > MAX_ZIFFERN) {
            nimm("P" + KEINE_ZIFFER.matcher(zahl).replaceAll(""), original);
            return;
        }
        String punkt = (TAUSENDER.matcher(zahl).matches() ? zahl.replace(".", "") : zahl).replace(',', '.');
        String wert = new BigDecimal(punkt).stripTrailingZeros().toPlainString();
        angaben.add(new Angabe("N" + wert, auch, original));
        schluessel.add("N" + wert);
        schluessel.addAll(auch);
        schluessel.add("T" + wert + ":0");
    }

    private void nimm(String neu, String original) {
        schluessel.add(neu);
        angaben.add(new Angabe(neu, List.of(), original));
    }

    private static int zahl(String ziffern) {
        return Integer.parseInt(ziffern);
    }

    private static String klein(String wort) {
        return EmailSuchNormalisierung.normalisiere(KontaktMuster.klein(wort));
    }
}
