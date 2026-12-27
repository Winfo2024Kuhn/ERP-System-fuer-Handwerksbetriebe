package org.example.kalkulationsprogramm.service.emailki;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Setzt die Tabellen, Bilder und gesperrten Stammtext-Blöcke ({@code <div data-fest="N">}), die die KI nur als Platzhalter gesehen hat, wieder ein.
 *
 * <ul>
 *   <li>Jedes Element kommt genau einmal an die Stelle seines ersten Platzhalters zurück.</li>
 *   <li>Doppelte und erfundene Platzhalter (Nummer nicht vergeben) fallen weg.</li>
 *   <li>Fehlt ein Platzhalter, kommt das Element in Originalreihenfolge ans Ende.</li>
 *   <li>Eine Tabelle mitten in einem Absatz wird hinter den Absatz gesetzt (eine Tabelle darf
 *       nicht in {@code <p>} stehen).</li>
 *   <li>Gesperrte Blöcke stehen immer in Originalreihenfolge und nie in einem {@code <p>}.</li>
 *   <li>Platzhalter-ähnlicher Text mit fremder Kennung bleibt Text.</li>
 * </ul>
 */
final class EmailKiPlatzhalter {

    private static final Pattern MEHRFACHE_LEERZEICHEN = Pattern.compile("\\h{2,}+");

    private EmailKiPlatzhalter() {
    }

    static void setzeEin(Element body, VorbereiteterEntwurf entwurf) {
        List<String> feste = entwurf.festeElemente();
        boolean[] benutzt = new boolean[feste.size()];
        List<Element> bloecke = new ArrayList<>();
        Set<Element> beruehrt = new LinkedHashSet<>();
        Pattern muster = entwurf.platzhalterMuster();
        Map<Integer, Integer> reihenfolge = gesperrteInReihenfolge(body, entwurf);
        for (TextNode text : body.nodeStream(TextNode.class).toList()) {
            if (muster.matcher(text.getWholeText()).find()) {
                beruehrt.add(text.parent() instanceof Element eltern ? eltern : body);
                ersetze(text, muster, feste, benutzt, bloecke, reihenfolge);
            }
        }
        Map<Element, Node> letzteEinfuegung = new HashMap<>();
        for (Element tabelle : bloecke) {
            hebeAusAbsatz(tabelle, letzteEinfuegung, beruehrt);
        }
        for (Element element : beruehrt) {
            if (element != body && (element.normalName().equals("p") || element.normalName().equals("div"))) {
                entferneUmbruecheAmEnde(element);
                if (istLeer(element)) {
                    element.remove();
                }
            }
        }
        for (int i = 0; i < feste.size(); i++) {
            if (!benutzt[i] && entwurf.istGesperrt(i + 1)) {
                setzeGesperrtenNach(body, entwurf, i + 1);
            } else if (!benutzt[i]) {
                haengeAn(body, feste.get(i));
            }
        }
    }

    /** Vertauscht die KI gesperrte Blöcke, bekommt trotzdem jede Stelle den Block, der im Original dort an der Reihe war. */
    private static Map<Integer, Integer> gesperrteInReihenfolge(Element body, VorbereiteterEntwurf entwurf) {
        List<Integer> gefunden = entwurf.platzhalterMuster().matcher(body.wholeText()).results()
                .map(treffer -> Integer.valueOf(treffer.group(1)))
                .filter(nr -> nr >= 1 && nr <= entwurf.festeElemente().size() && entwurf.istGesperrt(nr)).distinct().toList();
        List<Integer> sortiert = gefunden.stream().sorted().toList();
        Map<Integer, Integer> neu = new HashMap<>();
        for (int i = 0; i < gefunden.size(); i++) {
            neu.put(gefunden.get(i), sortiert.get(i));
        }
        return neu;
    }

    /** Ein vergessener gesperrter Block kommt hinter seinen Vorgänger, sonst vor seinen Nachfolger, sonst wie im Original an Anfang oder Ende. */
    private static void setzeGesperrtenNach(Element body, VorbereiteterEntwurf entwurf, int nr) {
        String html = entwurf.festeElemente().get(nr - 1);
        for (int davor = nr - 1; davor >= 1; davor--) {
            Element nachbar = gesperrter(body, entwurf, davor);
            if (nachbar != null) {
                nachbar.after(html);
                return;
            }
        }
        for (int danach = nr + 1; danach <= entwurf.festeElemente().size(); danach++) {
            Element nachbar = gesperrter(body, entwurf, danach);
            if (nachbar != null) {
                nachbar.before(html);
                return;
            }
        }
        if (Jsoup.parseBodyFragment(entwurf.htmlFuerKi()).body().text().startsWith(entwurf.platzhalter(nr))) {
            body.prepend(html);
        } else {
            body.append(html);
        }
    }

    private static Element gesperrter(Element body, VorbereiteterEntwurf entwurf, int nr) {
        if (!entwurf.istGesperrt(nr)) {
            return null;
        }
        String nummer = Jsoup.parseBodyFragment(entwurf.festeElemente().get(nr - 1)).body().child(0).attr(EmailKiHtmlBereinigung.GESPERRT);
        return body.select("div[" + EmailKiHtmlBereinigung.GESPERRT + "]").stream()
                .filter(div -> div.attr(EmailKiHtmlBereinigung.GESPERRT).equals(nummer) && div.closest("table") == null)
                .findFirst().orElse(null);
    }

    private static void ersetze(TextNode text, Pattern muster, List<String> feste, boolean[] benutzt,
                                List<Element> bloecke, Map<Integer, Integer> reihenfolge) {
        String ganz = text.getWholeText();
        Matcher treffer = muster.matcher(ganz);
        List<Node> neu = new ArrayList<>();
        StringBuilder puffer = new StringBuilder();
        int position = 0;
        while (treffer.find()) {
            puffer.append(ganz, position, treffer.start());
            position = treffer.end();
            int gefunden = Integer.parseInt(treffer.group(1));
            int nr = reihenfolge.getOrDefault(gefunden, gefunden);
            if (nr >= 1 && nr <= feste.size() && !benutzt[nr - 1]) {
                benutzt[nr - 1] = true;
                leere(puffer, neu);
                neu.addAll(knotenAus(feste.get(nr - 1), bloecke));
            }
        }
        puffer.append(ganz, position, ganz.length());
        leere(puffer, neu);
        for (Node knoten : neu) {
            text.before(knoten);
        }
        text.remove();
    }

    private static void leere(StringBuilder puffer, List<Node> neu) {
        if (!puffer.isEmpty()) {
            neu.add(new TextNode(MEHRFACHE_LEERZEICHEN.matcher(puffer).replaceAll(" ")));
            puffer.setLength(0);
        }
    }

    private static List<Node> knotenAus(String html, List<Element> bloecke) {
        List<Node> knoten = new ArrayList<>(Jsoup.parseBodyFragment(html).body().childNodes());
        for (Node einzeln : knoten) {
            if (einzeln instanceof Element element && element.isBlock()) {
                bloecke.add(element);
            }
        }
        return knoten;
    }

    private static void hebeAusAbsatz(Element tabelle, Map<Element, Node> letzteEinfuegung, Set<Element> beruehrt) {
        Element absatz = tabelle.parents().stream()
                .filter(eltern -> eltern.normalName().equals("p"))
                .findFirst().orElse(null);
        if (absatz == null) {
            return;
        }
        Node vorher = tabelle.previousSibling();
        Node nachher = tabelle.nextSibling();
        tabelle.remove();
        if (vorher instanceof TextNode links && nachher instanceof TextNode rechts
                && links.getWholeText().endsWith(" ") && rechts.getWholeText().startsWith(" ")) {
            rechts.text(rechts.getWholeText().stripLeading());
        }
        letzteEinfuegung.getOrDefault(absatz, absatz).after(tabelle);
        letzteEinfuegung.put(absatz, tabelle);
        beruehrt.add(absatz);
    }

    private static void entferneUmbruecheAmEnde(Element element) {
        Node letzter = element.lastChild();
        while (letzter != null && (istUmbruch(letzter) || letzter instanceof TextNode text && text.isBlank())) {
            Node davor = letzter.previousSibling();
            letzter.remove();
            letzter = davor;
        }
    }

    private static boolean istUmbruch(Node knoten) {
        return knoten instanceof Element element && element.normalName().equals("br");
    }

    private static boolean istLeer(Element element) {
        return element.text().isBlank() && element.select("img, table, div[" + EmailKiHtmlBereinigung.GESPERRT + "]").isEmpty();
    }

    private static void haengeAn(Element body, String html) {
        List<Node> knoten = knotenAus(html, new ArrayList<>());
        boolean istTabelle = knoten.stream().anyMatch(k -> k instanceof Element e && e.normalName().equals("table"));
        Element ziel = istTabelle ? body : body.appendElement("p");
        knoten.forEach(ziel::appendChild);
    }
}
