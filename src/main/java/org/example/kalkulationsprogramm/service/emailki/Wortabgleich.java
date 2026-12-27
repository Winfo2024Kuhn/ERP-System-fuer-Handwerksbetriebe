package org.example.kalkulationsprogramm.service.emailki;

import org.example.kalkulationsprogramm.util.suche.EmailSuchNormalisierung;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Prüft, wie viele wesentliche Wörter eines Satzes in einem Text wieder vorkommen. Umlaute, Groß/Klein und Beugung
 * („komme“, „kommen“) spielen keine Rolle; Füllwörter zählen nicht. Dient als Rückfall, wenn die KI ihre Fundstelle
 * falsch zitiert.
 */
final class Wortabgleich {

    private static final int MIN_WORT = 4;
    private static final Pattern KEIN_BUCHSTABE = Pattern.compile("[^\\p{L}]++");
    private static final Set<String> FUELLWOERTER = Set.of("aber", "alle", "allem", "allen", "aller", "alles", "also", "auch", "beim",
            "bitte", "dann", "darf", "dass", "dein", "deine", "deinen", "deiner", "dem", "denn", "dies", "diese", "diesem", "diesen",
            "dieser", "dieses", "doch", "dort", "durch", "einem", "einen", "einer", "eines", "eine", "euch", "euer", "eure", "fur",
            "gern", "gerne", "habe", "haben", "habt", "hatte", "hatten", "hier", "ihnen", "ihre", "ihrem", "ihren", "ihrer", "kann",
            "konnen", "konnt", "konnten", "leider", "mal", "mein", "meine", "meinem", "meinen", "meiner", "mich", "mochte", "mochten",
            "muss", "mussen", "nach", "nicht", "noch", "oder", "schon", "sehr", "sein", "seine", "sich", "sind", "soll", "sollen",
            "uber", "unser", "unsere", "unserem", "unseren", "unserer", "viel", "viele", "vielen", "wann", "ware", "waren", "wegen",
            "weil", "wenn", "werde", "werden", "wird", "wurde", "wurden", "wollen", "zum", "zur", "zwar", "dank", "danke", "hallo");
    private static final Set<String> KURZE_FUELLWOERTER = Set.of("der", "die", "das", "den", "des", "und", "wir", "ich", "sie", "ihr", "ist", "hat",
            "bis", "von", "vom", "mit", "bei", "aus", "auf", "fur", "ein", "man", "uns", "nur", "uhr", "war", "bin", "dir", "mir", "ihn", "ihm", "wie",
            "was", "wer", "erst", "statt");
    private static final Set<String> VERNEINUNGEN = Set.of("nicht", "nichts", "nie", "niemals", "ohne", "weder", "unmoglich", "niemand", "nich", "nix", "ned");

    private final Set<String> woerter;

    Wortabgleich(String text) {
        this.woerter = new LinkedHashSet<>(woerter(text));
    }

    /** Anteil 0 bis 1 der wesentlichen Wörter von {@code satz}, die hier vorkommen; {@code NaN}, wenn er keine hat. */
    double anteil(String satz) {
        List<String> gesucht = wesentliche(satz);
        return gesucht.isEmpty() ? Double.NaN : anteil(gesucht);
    }

    /** Anteil der schon zerlegten Wörter, die hier vorkommen; 0 ohne Wörter. */
    double anteil(List<String> gesucht) {
        return gesucht.isEmpty() ? 0 : (double) gesucht.stream().filter(this::kommtVor).count() / gesucht.size();
    }

    /** Kommt wirklich jedes Wort vor, auch die kurzen? Für Sätze ohne wesentliche Wörter („Passt so.“). */
    boolean hatAlle(String satz) {
        List<String> gesucht = woerter(satz);
        return !gesucht.isEmpty() && woerter.containsAll(gesucht);
    }

    boolean verneint() {
        return woerter.stream().anyMatch(w -> VERNEINUNGEN.contains(w) || w.startsWith("kein"));
    }

    static List<String> wesentliche(String satz) {
        return woerter(satz).stream().filter(w -> w.length() >= MIN_WORT && !FUELLWOERTER.contains(w)).distinct().toList();
    }

    /** Wie {@link #wesentliche}, aber auch kurze Hauptwörter wie „Tor“; daran erkennt man, wovon ein Teilsatz handelt. */
    static List<String> kennzeichnende(String satz) {
        return woerter(satz).stream().filter(w -> w.length() >= 3 && !FUELLWOERTER.contains(w) && !KURZE_FUELLWOERTER.contains(w)
                && !VERNEINUNGEN.contains(w) && !w.startsWith("kein")).distinct().toList();
    }

    Set<String> alle() {
        return woerter;
    }

    boolean kommtVor(String wort) {
        return woerter.contains(wort) || woerter.stream().anyMatch(anderes -> verwandt(wort, anderes));
    }

    /** Gleiches Ende bei zusammengesetzten Wörtern oder gleicher Wortanfang: mindestens vier Zeichen und fast das ganze kürzere Wort. */
    private static boolean verwandt(String a, String b) {
        // „mitbringen“ und „bringen … mit“, „Treppengeländer“ und „Geländer“
        if (a.endsWith(b) && b.length() > MIN_WORT || b.endsWith(a) && a.length() > MIN_WORT) {
            return true;
        }
        if (istAnfang(a, b) || istAnfang(b, a)) {
            return true;
        }
        int kurz = Math.min(a.length(), b.length());
        int gleich = 0;
        while (gleich < kurz && a.charAt(gleich) == b.charAt(gleich)) {
            gleich++;
        }
        return gleich >= MIN_WORT && gleich >= kurz - 2 && Math.abs(a.length() - b.length()) <= 4;
    }

    /** „Strom“ in „Stromanschluss“, „Zaun“ in „Zaunelemente“; kurze Wörter nur bei deutlich längeren, sonst träfe „Wand“ auch „wandern“. */
    private static boolean istAnfang(String lang, String anfang) {
        return lang.startsWith(anfang) && (anfang.length() > MIN_WORT || anfang.length() == MIN_WORT && lang.length() >= 2 * MIN_WORT);
    }

    private static List<String> woerter(String text) {
        return KEIN_BUCHSTABE.splitAsStream(EmailSuchNormalisierung.normalisiere(text)).filter(w -> !w.isEmpty()).toList();
    }
}
