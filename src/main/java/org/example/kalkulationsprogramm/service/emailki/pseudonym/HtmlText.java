package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.util.KontaktMuster;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeVisitor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Der Text eines HTML-Baums am Stück, damit ein Wert auch gefunden wird, wenn Formatierung mitten hindurch geht
 * („Stahlwerk &lt;b&gt;Nordheim&lt;/b&gt;“). Der Ersatz kommt als Ganzes dorthin, wo der größte Teil des Werts stand; war ein
 * Teil davon ein Link, dann dorthin. Leer gewordene Formatierung fällt weg.
 */
final class HtmlText {

    private record Teil(TextNode knoten, int start, StringBuilder text, int laenge) {

        int ende() {
            return start + laenge;
        }

        int anteil(Fund fund) {
            return Math.min(fund.ende(), ende()) - Math.max(fund.start(), start);
        }
    }

    private final Element wurzel;
    private final StringBuilder gesamt = new StringBuilder();
    private final List<Teil> teile = new ArrayList<>();

    private HtmlText(Element wurzel) {
        this.wurzel = wurzel;
        wurzel.traverse(new NodeVisitor() {
            @Override
            public void head(Node knoten, int tiefe) {
                if (knoten instanceof TextNode text) {
                    String inhalt = KontaktMuster.zusammengesetzt(text.getWholeText());
                    teile.add(new Teil(text, gesamt.length(), new StringBuilder(inhalt), inhalt.length()));
                    gesamt.append(inhalt);
                } else {
                    grenze(knoten);
                }
            }

            @Override
            public void tail(Node knoten, int tiefe) {
                grenze(knoten);
            }
        });
    }

    /** @param suche liefert die Fundstellen im Text, aufsteigend und ohne Überschneidung */
    static void ersetze(Element wurzel, Function<String, List<Fund>> suche) {
        HtmlText text = new HtmlText(wurzel);
        // Von hinten nach vorn: So stimmen die Stellen davor weiter.
        suche.apply(text.gesamt.toString()).reversed().forEach(text::ersetze);
        text.schreibe();
    }

    private void grenze(Node knoten) {
        if (knoten instanceof Element element && (element.isBlock() || element.normalName().equals("br"))
                && !gesamt.isEmpty() && gesamt.charAt(gesamt.length() - 1) != '\n') {
            gesamt.append('\n');
        }
    }

    private void ersetze(Fund fund) {
        List<Teil> betroffen = teile.stream().filter(teil -> teil.anteil(fund) > 0).toList();
        Teil ziel = null;
        for (Teil teil : betroffen) {
            if (ziel == null || gewicht(teil, fund) > gewicht(ziel, fund)) {
                ziel = teil;
            }
        }
        for (Teil teil : betroffen) {
            int von = Math.max(fund.start(), teil.start()) - teil.start();
            int bis = Math.min(fund.ende(), teil.ende()) - teil.start();
            teil.text().replace(von, bis, teil == ziel ? fund.neu() : "");
        }
    }

    private static int gewicht(Teil teil, Fund fund) {
        return teil.anteil(fund) + (teil.knoten().parent() instanceof Element e && e.closest("a") != null ? gesamtlaenge(fund) : 0);
    }

    private static int gesamtlaenge(Fund fund) {
        return fund.ende() - fund.start();
    }

    private void schreibe() {
        for (Teil teil : teile) {
            String neu = teil.text().toString();
            if (!neu.equals(teil.knoten().getWholeText())) {
                teil.knoten().text(neu);
                if (neu.isEmpty()) {
                    entferneLeere(teil.knoten());
                }
            }
        }
    }

    private void entferneLeere(Node knoten) {
        Node weg = knoten;
        // Absätze und Tabellenzellen bleiben auch leer stehen, sonst verrutscht die Tabelle.
        while (weg != wurzel && weg != null && weg.childNodeSize() == 0 && !(weg instanceof Element element && element.isBlock())) {
            Node eltern = weg.parent();
            weg.remove();
            weg = eltern;
        }
    }
}
