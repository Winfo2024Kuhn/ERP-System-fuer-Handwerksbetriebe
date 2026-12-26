package org.example.kalkulationsprogramm.service.signatur;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;

/**
 * Setzt die Werte in eigenes Signatur-HTML ein. Gearbeitet wird am eingelesenen HTML-Baum, nicht am Text: Ein Wert
 * landet immer als reiner Text oder als ganzer Attributwert und kann weder ein Element öffnen noch aus einem Attribut
 * ausbrechen. Jede Stelle wird genau einmal gelesen – ein Name wie <code>{{EMAIL}}</code> bleibt, wie er ist.
 */
final class EigenesHtmlEinsetzer {

    /** Element fällt samt Inhalt weg, wenn die genannte Angabe leer ist. */
    static final String DATA_WENN = "data-wenn";

    /** Alles, was wie ein Platzhalter aussieht – auch falsch geschriebene; die stehen nie in einer Mail. */
    static final Pattern MARKE = Pattern.compile("\\{\\{([^{}]{0,60}+)}}");

    private EigenesHtmlEinsetzer() {
    }

    static String setzeEin(String vorlage, SignaturWerte werte) {
        Document doc = lese(vorlage);
        for (Element element : doc.body().select("[" + DATA_WENN + "]")) {
            boolean leer = ausWenn(element.attr(DATA_WENN)).map(p -> !werte.hat(p)).orElse(false);
            element.removeAttr(DATA_WENN);
            if (leer) {
                element.remove();
            }
        }
        for (Element element : doc.body().getAllElements()) {
            for (Attribute attribut : element.attributes().asList()) {
                if (attribut.getValue().contains("{{")) {
                    element.attr(attribut.getKey(), attributwert(attribut, werte));
                }
            }
            for (TextNode text : List.copyOf(element.textNodes())) {
                if (text.getWholeText().contains("{{")) {
                    setzeText(text, ersetze(text.getWholeText(), p -> p.istBild() ? "" : werte.wert(p)));
                }
            }
        }
        doc.body().select("img").forEach(bild -> {
            if (bild.attr("src").isBlank()) {
                bild.remove();
            }
        });
        doc.body().select("a[href]").forEach(link -> {
            if (link.attr("href").isBlank()) {
                link.removeAttr("href");
            }
        });
        return doc.body().html();
    }

    static Document lese(String html) {
        Document doc = Jsoup.parseBodyFragment(html);
        doc.outputSettings().prettyPrint(false);
        return doc;
    }

    /** Angabe aus {@code data-wenn}; Kleinschreibung und versehentliche Klammern stören nicht. */
    static java.util.Optional<SignaturPlatzhalter> ausWenn(String wert) {
        return SignaturPlatzhalter.ausName(wert.replace("{", "").replace("}", "").strip().toUpperCase(Locale.ROOT));
    }

    private static String attributwert(Attribute attribut, SignaturWerte werte) {
        Function<SignaturPlatzhalter, String> wert = switch (attribut.getKey()) {
            // Im CSS wirkt nur die geprüfte Farbe, sonst könnte ein Name Stile einschleusen.
            case "style", "color", "bgcolor" -> p -> p == SignaturPlatzhalter.FARBE ? werte.wert(p) : "";
            case "src" -> werte::wert;
            default -> p -> p.istBild() ? "" : werte.wert(p);
        };
        return ersetze(attribut.getValue(), wert);
    }

    private static String ersetze(String text, Function<SignaturPlatzhalter, String> wert) {
        return MARKE.matcher(text).replaceAll(treffer -> Matcher.quoteReplacement(
                SignaturPlatzhalter.ausName(treffer.group(1)).map(wert).orElse("")));
    }

    /** <code>{{ NAME }}</code> wird zu <code>{{NAME}}</code>; Unbekanntes bleibt stehen. */
    static String ohneLeerzeichen(String text) {
        return !text.contains("{{") ? text : MARKE.matcher(text).replaceAll(treffer -> Matcher.quoteReplacement(
                SignaturPlatzhalter.ausName(treffer.group(1)).map(SignaturPlatzhalter::marke).orElse(treffer.group())));
    }

    /** Zeilenumbrüche (nur das Kleingedruckte hat welche) werden zu {@code <br>}. */
    private static void setzeText(TextNode knoten, String text) {
        List<String> zeilen = text.lines().toList();
        for (int i = 0; i < zeilen.size(); i++) {
            if (i > 0) {
                knoten.before(new Element("br"));
            }
            knoten.before(new TextNode(zeilen.get(i)));
        }
        knoten.remove();
    }
}
