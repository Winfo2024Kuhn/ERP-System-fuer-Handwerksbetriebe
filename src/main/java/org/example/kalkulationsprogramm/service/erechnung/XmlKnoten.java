package org.example.kalkulationsprogramm.service.erechnung;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Ein Element einer schon sicher gelesenen XML ({@code SicheresXml}) mit Pfaden über die lokalen
 * Namen, ohne Rücksicht auf Präfixe: {@code knoten.text("Item/Name")}. Fehlt etwas auf dem Weg,
 * kommt ein leerer Knoten bzw. {@code null} zurück – nie eine Ausnahme.
 */
final class XmlKnoten {

    private static final XmlKnoten LEER = new XmlKnoten(null);

    private final Element element;

    private XmlKnoten(Element element) {
        this.element = element;
    }

    static XmlKnoten von(Element element) {
        return element == null ? LEER : new XmlKnoten(element);
    }

    /** Das Element selbst – {@code null} beim leeren Knoten. */
    Element element() {
        return element;
    }

    /** Das erste Element am Ende des Pfads ({@code "A/B/C"}, jeweils direkte Kinder). */
    XmlKnoten kind(String pfad) {
        XmlKnoten knoten = this;
        for (String teil : pfad.split("/")) {
            List<XmlKnoten> kinder = knoten.kinder(teil);
            knoten = kinder.isEmpty() ? LEER : kinder.get(0);
        }
        return knoten;
    }

    /** Alle Elemente am Ende des Pfads; für die Schritte davor zählt jeweils das erste. */
    List<XmlKnoten> alle(String pfad) {
        int schnitt = pfad.lastIndexOf('/');
        XmlKnoten eltern = schnitt < 0 ? this : kind(pfad.substring(0, schnitt));
        return eltern.kinder(schnitt < 0 ? pfad : pfad.substring(schnitt + 1));
    }

    /** Text am Ende des Pfads, ohne Rand-Leerraum; {@code null}, wenn er fehlt oder leer ist. */
    String text(String pfad) {
        return kind(pfad).text();
    }

    String text() {
        if (element == null) {
            return null;
        }
        String text = element.getTextContent();
        return text == null || text.isBlank() ? null : text.strip();
    }

    String attribut(String name) {
        if (element == null || !element.hasAttribute(name)) {
            return null;
        }
        String wert = element.getAttribute(name);
        return wert.isBlank() ? null : wert.strip();
    }

    /** Zahl am Ende des Pfads; {@code null}, wenn sie fehlt oder keine Zahl ist. */
    BigDecimal zahl(String pfad) {
        return kind(pfad).zahl();
    }

    /** Der eigene Text als Zahl. */
    BigDecimal zahl() {
        String text = text();
        if (text == null) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private List<XmlKnoten> kinder(String lokalerName) {
        List<XmlKnoten> treffer = new ArrayList<>();
        if (element == null) {
            return treffer;
        }
        for (Node kind = element.getFirstChild(); kind != null; kind = kind.getNextSibling()) {
            if (kind instanceof Element kindElement && lokalerName.equals(kindElement.getLocalName())) {
                treffer.add(new XmlKnoten(kindElement));
            }
        }
        return treffer;
    }
}
