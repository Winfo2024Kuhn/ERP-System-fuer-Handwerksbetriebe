package org.example.kalkulationsprogramm.service.emailki;

import org.example.kalkulationsprogramm.service.emailki.pseudonym.Pseudonyme;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Ein E-Mail-Entwurf, so wie er an die KI geht, plus alles, was die Nachbereitung braucht.
 *
 * @param htmlFuerKi     bereinigtes HTML des Texts; Tabellen und Bilder stehen darin als
 *                       Platzhalter {@code [[FEST_<kennung>_<nr>]]}
 * @param kennung        zufällige Kennung dieser Anfrage, kommt im Text des Nutzers nicht vor
 * @param festeElemente  bereinigtes HTML der Tabellen, Bilder und gesperrten Blöcke; Index 0 gehört zu Nummer 1
 * @param erlaubteLinks  Linkadressen der Eingabe; nur diese dürfen in der Antwort Links bleiben
 * @param platzhalterMuster findet die Platzhalter dieser Anfrage, auch mit Leerzeichen innerhalb
 *                       der Klammern; Gruppe 1 ist die Nummer. Wird einmal aus der Kennung gebaut.
 */
public record VorbereiteterEntwurf(String htmlFuerKi, String kennung, List<String> festeElemente,
                                   Set<String> erlaubteLinks, Pattern platzhalterMuster) {

    public VorbereiteterEntwurf {
        festeElemente = List.copyOf(festeElemente);
        erlaubteLinks = Set.copyOf(erlaubteLinks);
    }

    public VorbereiteterEntwurf(String htmlFuerKi, String kennung, List<String> festeElemente,
                                Set<String> erlaubteLinks) {
        this(htmlFuerKi, kennung, festeElemente, erlaubteLinks,
                Pattern.compile("\\[\\[\\h*+FEST_" + Pattern.quote(kennung) + "_(\\d{1,4}+)\\h*+]]"));
    }

    /** Derselbe Entwurf mit Beispielwerten statt der bekannten echten; die festen Elemente bleiben, die KI sieht sie nie. */
    public VorbereiteterEntwurf maskiert(Pseudonyme pseudonyme) {
        Document doc = dokument();
        pseudonyme.maskiere(doc.body());
        return new VorbereiteterEntwurf(doc.body().html(), kennung, festeElemente,
                erlaubteLinks.stream().map(pseudonyme::maskiere).collect(Collectors.toSet()), platzhalterMuster);
    }

    /** Text für die Suche nach Namen und Daten, eine Zeile je Absatz. */
    public String klartext() {
        return String.join("\n", EmailPunkte.zeilen(htmlFuerKi));
    }

    /** Linkadressen im Text, ohne die in Tabellen. */
    List<String> linksImText() {
        return dokument().select("a[href]").eachAttr("href").stream().distinct().toList();
    }

    private Document dokument() {
        Document doc = Jsoup.parseBodyFragment(htmlFuerKi);
        doc.outputSettings(EmailKiHtmlBereinigung.ausgabe());
        return doc;
    }

    /** {@code true}, wenn das feste Element {@code nr} (ab 1) ein gesperrter Stammtext-Block ist. */
    boolean istGesperrt(int nr) {
        return festeElemente.get(nr - 1).startsWith("<div " + EmailKiHtmlBereinigung.GESPERRT + "=");
    }

    /** {@code text} mit einem Leerzeichen an der Stelle jedes Platzhalters. */
    String ohnePlatzhalter(String text) {
        return platzhalterMuster.matcher(text).replaceAll(" ");
    }

    /** Platzhalter für das feste Element mit der Nummer {@code nr} (ab 1). */
    public String platzhalter(int nr) {
        return "[[FEST_" + kennung + "_" + nr + "]]";
    }

    /** {@code true}, wenn außer den Platzhaltern noch Text für die KI übrig ist. */
    public boolean hatText() {
        String text = dokument().body().text();
        return !platzhalterMuster().matcher(text).replaceAll("").isBlank();
    }
}
