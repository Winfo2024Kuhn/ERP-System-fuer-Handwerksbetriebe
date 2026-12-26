package org.example.kalkulationsprogramm.service.signatur;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.util.SignaturHtmlPruefung;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * Prüft eigenes Signatur-HTML des Admins (hochgeladen, eingetippt oder von der KI) und sagt verständlich, was entfernt
 * wurde oder fehlt. Baut auf {@link SignaturHtmlPruefung} auf; Platzhalter und {@code data-wenn} bleiben erhalten.
 */
public final class EigenesHtmlPruefung {

    /** Höchstlänge ohne eingebettete Bilder. */
    static final int MAX_ZEICHEN_OHNE_BILDER = 200_000;

    /** Link-Prüfung kennt nur echte Adressen; ein Platzhalter reist deshalb kurz als Adresse mit. */
    private static final String REISE_ADRESSE = "https://platzhalter.invalid/";

    /** Alles, was nachlädt oder ausgeführt wird; CSS-Escapes und Kommentare sind verboten, weil sie das verstecken könnten. */
    private static final Set<String> VERBOTENES_CSS = Set.of("url(", "image(", "image-set", "//", "expression",
            "javascript", "behavior", "binding", "\\", "/*", "@");
    private static final Set<String> VERBOTENE_EIGENSCHAFTEN = Set.of("position", "z-index");

    /** @param hinweise verständliche Sätze für den Admin; leer, wenn alles passt */
    public record Ergebnis(String html, List<String> hinweise) {
    }

    private EigenesHtmlPruefung() {
    }

    /** @throws UngueltigeEingabeException bei leerem oder zu großem HTML und unerlaubten Bildern */
    public static Ergebnis pruefe(String html) {
        if (html == null || html.isBlank()) {
            throw leer();
        }
        if (html.length() > SignaturHtmlPruefung.MAX_ZEICHEN) {
            throw new UngueltigeEingabeException("Die Signatur ist zu groß. Bitte kleinere Bilder verwenden.");
        }
        Document doc = Jsoup.parse(html);
        doc.outputSettings().prettyPrint(false);
        pruefeLaenge(doc);
        Set<String> hinweise = new LinkedHashSet<>();
        entferneAktives(doc, hinweise);
        for (Element element : doc.body().getAllElements()) {
            bereiteAttributeVor(element, hinweise);
            element.textNodes().forEach(text -> text.text(EigenesHtmlEinsetzer.ohneLeerzeichen(text.getWholeText())));
        }
        String sauber;
        try {
            sauber = SignaturHtmlPruefung.bereinigeVorlage(doc.body().html());
        } catch (IllegalArgumentException e) {
            throw new UngueltigeEingabeException(e.getMessage());
        }
        Document fertig = EigenesHtmlEinsetzer.lese(sauber);
        fertig.body().getAllElements().forEach(EigenesHtmlPruefung::platzhalterZurueck);
        String ergebnis = fertig.body().html();
        if (!SignaturHtmlErzeuger.hatInhalt(ergebnis)) {
            throw leer();
        }
        hinweise.addAll(platzhalterHinweise(fertig, ergebnis));
        return new Ergebnis(ergebnis, List.copyOf(hinweise));
    }

    private static UngueltigeEingabeException leer() {
        return new UngueltigeEingabeException("Das HTML ist leer. Bitte füge den Code deiner Signatur ein.");
    }

    private static void pruefeLaenge(Document doc) {
        if (laengeOhneBilder(doc) > MAX_ZEICHEN_OHNE_BILDER) {
            throw new UngueltigeEingabeException("Das HTML ist zu lang (höchstens 200.000 Zeichen ohne eingebettete Bilder).");
        }
    }

    static int laengeOhneBilder(Document doc) {
        return doc.html().length() - doc.select("img[src^=data:]").stream().mapToInt(b -> b.attr("src").length()).sum();
    }

    private static void entferneAktives(Document doc, Set<String> hinweise) {
        if (!doc.select("script").isEmpty()) {
            hinweise.add("Skripte wurden entfernt.");
        }
        if (!doc.select("style, link").isEmpty()) {
            hinweise.add("Stil-Blöcke (<style>) wurden entfernt. E-Mail-Programme brauchen den Stil direkt am Element (style=\"…\").");
        }
        if (!doc.body().select("form, input, button, select, textarea, iframe, object, embed, svg, video, audio").isEmpty()) {
            hinweise.add("Formulare, Videos, SVG-Grafiken und eingebettete Seiten wurden entfernt. Sie funktionieren in E-Mails nicht.");
        }
        doc.select("script, style, link, title, form input, button, select, textarea, iframe, object, embed, svg").remove();
    }

    private static void bereiteAttributeVor(Element element, Set<String> hinweise) {
        for (Attribute attribut : new ArrayList<>(element.attributes().asList())) {
            String name = attribut.getKey().toLowerCase(Locale.ROOT);
            attribut.setValue(EigenesHtmlEinsetzer.ohneLeerzeichen(attribut.getValue()));
            if (name.equals("data-system-placeholder") || name.equals("data-signature-id")) {
                element.removeAttr(attribut.getKey());
            } else if (name.startsWith("on")) {
                element.removeAttr(attribut.getKey());
                hinweise.add("Klick- und andere Aktionen (onclick …) wurden entfernt.");
            } else if (name.equals("style")) {
                bereinigeStil(element, attribut.getValue(), hinweise);
            } else if (name.equals("href") || name.equals("src")) {
                bereiteAdresseVor(element, name, attribut.getValue().strip(), hinweise);
            }
        }
    }

    private static void bereinigeStil(Element element, String stil, Set<String> hinweise) {
        StringBuilder sauber = new StringBuilder();
        for (String angabe : stil.split(";")) {
            String klein = angabe.toLowerCase(Locale.ROOT);
            int doppelpunkt = klein.indexOf(':');
            if (angabe.isBlank()) {
                continue;
            }
            if (doppelpunkt < 0 || VERBOTENES_CSS.stream().anyMatch(klein::contains)
                    || VERBOTENE_EIGENSCHAFTEN.contains(klein.substring(0, doppelpunkt).strip())) {
                hinweise.add("Einzelne Stil-Angaben wurden entfernt (z. B. Hintergrundbilder oder feste Positionen).");
            } else {
                sauber.append(angabe.strip()).append(';');
            }
        }
        if (sauber.isEmpty()) {
            element.removeAttr("style");
        } else {
            element.attr("style", sauber.toString());
        }
    }

    private static void bereiteAdresseVor(Element element, String attribut, String wert, Set<String> hinweise) {
        Matcher marke = EigenesHtmlEinsetzer.MARKE.matcher(wert);
        if (marke.matches()) {
            boolean passt = SignaturPlatzhalter.ausName(marke.group(1))
                    .map(p -> attribut.equals("src") ? p.istBild() : p.istLink()).orElse(false);
            if (passt) {
                element.attr(attribut, REISE_ADRESSE + marke.group(1));
                return;
            }
            element.removeAttr(attribut);
            hinweise.add(attribut.equals("src") ? "Als Bild gehen nur {{FOTO}}, {{LOGO}} und {{BANNER}}. Ein anderer Platzhalter wurde entfernt."
                    : "Für Links gibt es {{TELEFON_LINK}}, {{MOBIL_LINK}}, {{EMAIL_LINK}} und {{WEBSITE_LINK}}. Ein anderer Platzhalter wurde entfernt.");
            return;
        }
        String klein = wert.toLowerCase(Locale.ROOT);
        boolean erlaubt = klein.startsWith("https://") || (attribut.equals("src") ? klein.startsWith("data:")
                : klein.startsWith("http://") || klein.startsWith("mailto:") || klein.startsWith("tel:"));
        if (!erlaubt) {
            element.removeAttr(attribut);
            hinweise.add(attribut.equals("src") ? "Ein Bild ohne sichere, vollständige Adresse (https://…) wurde entfernt. Nimm einen https-Link oder bette das Bild ein."
                    : "Ein Link ohne vollständige Adresse (https://…) wurde entfernt.");
        }
    }

    private static void platzhalterZurueck(Element element) {
        for (String attribut : List.of("href", "src")) {
            String wert = element.attr(attribut);
            if (wert.startsWith(REISE_ADRESSE)) {
                SignaturPlatzhalter.ausName(wert.substring(REISE_ADRESSE.length()))
                        .ifPresentOrElse(p -> element.attr(attribut, p.marke()), () -> element.removeAttr(attribut));
            }
        }
        if (element.normalName().equals("img") && element.attr("src").isBlank()) {
            element.remove();
        }
    }

    private static List<String> platzhalterHinweise(Document doc, String html) {
        List<String> hinweise = new ArrayList<>();
        if (!html.contains(SignaturPlatzhalter.NAME.marke())) {
            hinweise.add("{{NAME}} fehlt: In der Signatur steht dann kein Name.");
        }
        EigenesHtmlEinsetzer.MARKE.matcher(html).results().map(t -> t.group(1)).distinct()
                .filter(name -> SignaturPlatzhalter.ausName(name).isEmpty()).limit(5)
                .forEach(name -> hinweise.add("Den Platzhalter {{" + Jsoup.parse(name).text() + "}} gibt es nicht. Die Stelle bleibt leer."));
        doc.body().select("[" + EigenesHtmlEinsetzer.DATA_WENN + "]").eachAttr(EigenesHtmlEinsetzer.DATA_WENN).stream().distinct()
                .filter(name -> EigenesHtmlEinsetzer.ausWenn(name).isEmpty()).limit(5)
                .forEach(name -> hinweise.add("data-wenn=\"" + (name.length() > 40 ? name.substring(0, 40) + "…" : name)
                        + "\" kennt das Programm nicht. Der Teil wird immer angezeigt."));
        return hinweise;
    }
}
