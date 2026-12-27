package org.example.kalkulationsprogramm.service.emailki;

import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Entfernt den Rahmen, den Sprachmodelle gern um eine HTML-Antwort legen: eine Einleitung am
 * Anfang („Hier ist der überarbeitete Text:“) und eine Grußformel samt Namen am Ende
 * („Viele Grüße<br>Max Mustermann“). Die Signatur fügt das Programm selbst an.
 *
 * <p>Gearbeitet wird zeilenweise: Eine Zeile ist ein Absatz der obersten Ebene oder ein
 * durch {@code <br>} getrennter Teil davon. Ob eine Zeile Einleitung, Gruß oder Name ist, entscheidet
 * {@link Mailzeilen}. Was sinngemäß vom Nutzer kommt, bleibt: eine Zeile, deren wesentliche Wörter
 * überwiegend im Entwurf stehen, ein PS und jeder Satz nach dem Gruß.
 */
final class EmailKiAntwortRahmen {

    /** Ab diesem Anteil gemeinsamer wesentlicher Wörter gilt eine Zeile als vom Nutzer. */
    private static final double VOM_NUTZER = 0.5;

    private EmailKiAntwortRahmen() {
    }

    static void entferne(Element body, String entwurfText) {
        List<Zeile> zeilen = zeilen(body);
        Set<Element> geleert = new LinkedHashSet<>();
        Wortabgleich entwurf = new Wortabgleich(entwurfText);
        for (Zeile zeile : zeilen) {
            String text = zeile.text();
            if (text.isBlank()) {
                continue;
            }
            if (!Mailzeilen.istEinleitung(text) || entwurf.anteil(text) > VOM_NUTZER) {
                break;
            }
            zeile.entferne(geleert);
        }
        for (int nummer : Mailzeilen.schlusszeilen(zeilen.stream().map(Zeile::text).toList())) {
            zeilen.get(nummer).entferne(geleert);
        }
        for (Element block : geleert) {
            while (block.firstChild() instanceof Element erstes && erstes.normalName().equals("br")) {
                erstes.remove();
            }
            if (block != body && block.childNodeSize() == 0) {
                block.remove();
            }
        }
    }

    private static List<Zeile> zeilen(Element body) {
        List<Zeile> zeilen = new ArrayList<>();
        List<Node> lose = new ArrayList<>();
        for (Node knoten : new ArrayList<>(body.childNodes())) {
            if (knoten instanceof Element element && element.isBlock()) {
                zeilen.addAll(teileAnUmbruechen(lose));
                lose = new ArrayList<>();
                zeilen.addAll(element.normalName().equals("p") || element.normalName().equals("div")
                        ? teileAnUmbruechen(element.childNodes())
                        : List.of(new Zeile(List.of(element))));
            } else {
                lose.add(knoten);
            }
        }
        zeilen.addAll(teileAnUmbruechen(lose));
        return zeilen;
    }

    /** Zerlegt Geschwister an {@code <br>}; der Umbruch gehört zur folgenden Zeile. */
    private static List<Zeile> teileAnUmbruechen(List<Node> geschwister) {
        List<Zeile> zeilen = new ArrayList<>();
        List<Node> aktuell = new ArrayList<>();
        for (Node knoten : new ArrayList<>(geschwister)) {
            if (knoten instanceof Element element && element.normalName().equals("br") && !aktuell.isEmpty()) {
                zeilen.add(new Zeile(aktuell));
                aktuell = new ArrayList<>();
            }
            aktuell.add(knoten);
        }
        if (!aktuell.isEmpty()) {
            zeilen.add(new Zeile(aktuell));
        }
        return zeilen;
    }

    private record Zeile(List<Node> knoten) {

        String text() {
            StringBuilder text = new StringBuilder();
            for (Node knoten : knoten) {
                if (knoten instanceof TextNode textKnoten) {
                    text.append(textKnoten.text());
                } else if (knoten instanceof Element element) {
                    text.append(element.text());
                }
            }
            return text.toString().strip();
        }

        void entferne(Set<Element> geleert) {
            for (Node einzeln : knoten) {
                if (einzeln.parent() instanceof Element eltern) {
                    geleert.add(eltern);
                }
                einzeln.remove();
            }
        }
    }
}
