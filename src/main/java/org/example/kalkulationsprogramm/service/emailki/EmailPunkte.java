package org.example.kalkulationsprogramm.service.emailki;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zerlegt den eigenen Text einer Mail in die Punkte, die nach der KI alle noch da sein müssen: Sätze und
 * Listeneinträge, ohne Anrede, Grußformel und Name ({@link Mailzeilen}). Im Zweifel bleiben zwei Sätze ein Punkt.
 */
final class EmailPunkte {

    /** Mehr nummerierte Punkte überfordern die KI; benachbarte werden dann zusammengefasst. */
    static final int MAX_PUNKTE = 80;
    private static final int BLICK_VORAUS = 15;

    private static final Pattern SATZENDE = Pattern.compile("[.!?…]++[\"“”')]*+\\s++");
    private static final Pattern STICHWORT_TRENNER = Pattern.compile("[,;]\\s++");
    private static final Pattern LETZTES_WORT = Pattern.compile("(?<![^\\s(])\\S{1,20}+$");
    private static final Pattern LEERRAUM = Pattern.compile("[\\s\\u00A0]++");
    private static final Pattern HAT_INHALT = Pattern.compile("[\\p{L}\\p{N}]");
    private static final Set<String> ABKUERZUNGEN = Set.of("ca", "bzw", "evtl", "ggf", "inkl", "exkl", "zzgl", "abzgl", "mwst", "nr", "str",
            "tel", "usw", "etc", "dr", "prof", "hr", "fr", "fam", "dipl", "ing", "max", "min", "std", "stk", "bspw", "vgl", "gem", "art",
            "abs", "pos", "ps", "p.s", "z.b", "d.h", "u.a", "i.d.r", "o.ä", "v.a", "s.o", "s.u");

    private EmailPunkte() {
    }

    /** @param istPlatzhalter erkennt Zeilen, die nur für eine Tabelle, ein Bild oder festen Text stehen */
    static List<String> ausHtml(String html, Predicate<String> istPlatzhalter) {
        List<String> punkte = new ArrayList<>();
        for (String zeile : inhaltszeilen(html)) {
            if (!istPlatzhalter.test(zeile)) {
                punkte.addAll(saetze(zeile));
            }
        }
        return zusammengefasst(punkte.stream().filter(p -> HAT_INHALT.matcher(p).find()).toList());
    }

    /** Stichworte stehen oft mit Kommas in einer Zeile; jedes ist ein eigener Punkt. */
    static List<String> ausStichworten(String html) {
        return zusammengefasst(ausHtml(html, zeile -> false).stream().flatMap(STICHWORT_TRENNER::splitAsStream)
                .map(String::strip).filter(p -> HAT_INHALT.matcher(p).find()).toList());
    }

    /** Text je Zeile: Blöcke, Listeneinträge und {@code <br>} trennen. */
    static List<String> zeilen(String html) {
        Element body = Jsoup.parseBodyFragment(html).body();
        body.select("br").forEach(br -> br.replaceWith(new TextNode("\n")));
        for (Element block : body.select("p, div, h1, h2, h3, h4, blockquote, ul, ol, li")) {
            block.before("\n").after("\n");
        }
        return body.wholeText().lines().map(z -> LEERRAUM.matcher(z).replaceAll(" ").strip()).filter(z -> !z.isEmpty()).toList();
    }

    private static List<String> inhaltszeilen(String html) {
        List<String> zeilen = new ArrayList<>(zeilen(html));
        List<Integer> rahmen = Mailzeilen.schlusszeilen(zeilen);
        rahmen.forEach(nummer -> zeilen.set(nummer, ""));
        if (!zeilen.isEmpty()) {
            zeilen.set(0, Mailzeilen.ohneAnrede(zeilen.getFirst()));
        }
        return zeilen;
    }

    static List<String> saetze(String zeile) {
        List<String> saetze = new ArrayList<>();
        int anfang = 0;
        Matcher ende = SATZENDE.matcher(zeile);
        while (ende.find()) {
            if (zeile.charAt(ende.start()) != '.' || istSatzpunkt(zeile.substring(anfang, ende.start()), zeile.substring(ende.start(), Math.min(zeile.length(), ende.end() + BLICK_VORAUS)))) {
                saetze.add(zeile.substring(anfang, ende.end()).strip());
                anfang = ende.end();
            }
        }
        saetze.add(zeile.substring(anfang).strip());
        return saetze;
    }

    /** Nach einer Zahl („5. Januar“), einem einzelnen Buchstaben oder einer Abkürzung endet der Satz nicht, nach „Mo.“ nur manchmal. */
    private static boolean istSatzpunkt(String davor, String danach) {
        Matcher wort = LETZTES_WORT.matcher(davor.substring(Math.max(0, davor.length() - 21)));
        if (!wort.find()) {
            return true;
        }
        String letztes = wort.group().toLowerCase(Locale.ROOT);
        if (Wochentage.istKurz(wort.group()) && !ABKUERZUNGEN.contains(letztes)) {
            return Wochentage.endetSatz(davor, danach);
        }
        return letztes.length() > 1 && !Character.isDigit(letztes.charAt(letztes.length() - 1)) && !ABKUERZUNGEN.contains(letztes);
    }

    private static List<String> zusammengefasst(List<String> punkte) {
        int je = (punkte.size() + MAX_PUNKTE - 1) / MAX_PUNKTE;
        if (je <= 1) {
            return punkte;
        }
        List<String> gruppen = new ArrayList<>();
        for (int i = 0; i < punkte.size(); i += je) {
            gruppen.add(String.join(" ", punkte.subList(i, Math.min(i + je, punkte.size()))));
        }
        return gruppen;
    }
}
