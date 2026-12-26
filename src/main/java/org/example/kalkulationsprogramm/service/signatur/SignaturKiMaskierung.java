package org.example.kalkulationsprogramm.service.signatur;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;

/**
 * Hält Firmen-, Personen- und Bilddaten von der KI fern, soweit sie erkennbar sind ({@link SignaturKiMuster}). Vor dem
 * Aufruf werden Bilder, Links, Nummern und fest eingetippte Firmenangaben durch Marken mit zufälliger Kennung ersetzt,
 * danach zeichengenau zurückgesetzt. Anderer eingetippter Text geht mit. Adressen, die weder im HTML noch im Wunsch
 * vorkamen, hat die KI erfunden – sie fliegen raus.
 */
final class SignaturKiMaskierung {

    private static final Set<String> ADRESSEN = Set.of("href", "src", "cite");
    private static final Set<String> KEIN_TEXT = Set.of("href", "src", "cite", "style", "width", "height", "data-wenn", "bgcolor",
            "color", "align", "valign", "border", "cellpadding", "cellspacing", "size", "face", "role", "target", "rel", "colspan",
            "rowspan", "scope", "span", "start", "type");
    static final String FREMDE_ADRESSE = "Die KI hat eine fremde Adresse eingebaut. Sie wurde entfernt.";

    private final Pattern angaben;
    private final String adressMarke;
    private final Pattern marke;
    private final String kennung;
    private final Map<String, String> werte = new LinkedHashMap<>();
    private final Map<String, String> markeJeWert = new LinkedHashMap<>();

    /** @param kennung zufällig je Anfrage, nur Kleinbuchstaben und Ziffern */
    SignaturKiMaskierung(String kennung, SignaturDaten daten) {
        this.kennung = kennung;
        this.angaben = SignaturKiMuster.fuer(daten);
        this.adressMarke = "https://marke-" + kennung + ".invalid/";
        this.marke = Pattern.compile("(?:\\[\\[" + Pattern.quote(kennung) + "-|" + Pattern.quote(adressMarke) + ")(\\d{1,6}+)(?:]])?+");
    }

    String maskiere(String html) {
        Document doc = EigenesHtmlEinsetzer.lese(html);
        for (Element element : doc.body().getAllElements()) {
            for (String attribut : ADRESSEN) {
                String wert = element.attr(attribut);
                if (!wert.isBlank() && !istPlatzhalter(wert)) {
                    element.attr(attribut, adressMarke + nummer(wert));
                }
            }
            for (Attribute attribut : element.attributes().asList()) {
                if (!KEIN_TEXT.contains(attribut.getKey())) {
                    element.attr(attribut.getKey(), maskiereText(attribut.getValue()));
                }
            }
            for (TextNode text : element.textNodes()) {
                text.text(maskiereText(text.getWholeText()));
            }
        }
        return doc.body().html();
    }

    /** Setzt die Marken zurück; meldet in {@code hinweise}, wenn eine erfundene Adresse entfernt wurde. */
    String zurueck(String html, String wunsch, Set<String> hinweise) {
        Document doc = EigenesHtmlEinsetzer.lese(html);
        for (Element element : doc.body().getAllElements()) {
            for (Attribute attribut : element.attributes().asList()) {
                boolean adresse = ADRESSEN.contains(attribut.getKey());
                String neu = adresse ? adresse(attribut.getValue(), wunsch, hinweise) : ohneMarken(attribut.getValue());
                if (adresse && neu.isEmpty()) {
                    element.removeAttr(attribut.getKey());
                } else {
                    element.attr(attribut.getKey(), neu);
                }
            }
            for (TextNode text : element.textNodes()) {
                text.text(ohneMarken(text.getWholeText()));
            }
        }
        return doc.body().html();
    }

    private String adresse(String wert, String wunsch, Set<String> hinweise) {
        if (istPlatzhalter(wert)) {
            return wert;
        }
        if (wert.startsWith(adressMarke)) {
            return werte.getOrDefault(wert.substring(adressMarke.length()), "");
        }
        if (!wert.isBlank() && wunsch.toLowerCase(Locale.ROOT).contains(kern(wert))) {
            return wert;
        }
        hinweise.add(FREMDE_ADRESSE);
        return "";
    }

    /** Adresse ohne Schema und Schrägstrich am Ende – so, wie sie jemand in einen Wunsch tippt. */
    private static String kern(String adresse) {
        String kern = adresse.toLowerCase(Locale.ROOT);
        for (String schema : List.of("https://", "http://", "mailto:", "tel:")) {
            if (kern.startsWith(schema)) {
                kern = kern.substring(schema.length());
            }
        }
        return kern.endsWith("/") ? kern.substring(0, kern.length() - 1) : kern;
    }

    /** Text mit den echten Werten statt der Marken; ein eingebettetes Bild ist als Text sinnlos und fällt weg. */
    String ohneMarken(String text) {
        return marke.matcher(text).replaceAll(t -> {
            String wert = werte.getOrDefault(t.group(1), "");
            return Matcher.quoteReplacement(wert.startsWith("data:") ? "" : wert);
        });
    }

    String maskiereText(String text) {
        return angaben.matcher(text).replaceAll(t -> Matcher.quoteReplacement(ersatz(t.group())));
    }

    private String ersatz(String fund) {
        if (istPlatzhalter(fund)) {
            return fund;
        }
        if (fund.startsWith("{{") && fund.endsWith("}}")) {
            return "{{" + maskiereText(fund.substring(2, fund.length() - 2)) + "}}";
        }
        return "[[" + kennung + "-" + nummer(fund) + "]]";
    }

    private String nummer(String wert) {
        return markeJeWert.computeIfAbsent(wert, w -> {
            String nummer = String.valueOf(werte.size() + 1);
            werte.put(nummer, w);
            return nummer;
        });
    }

    private static boolean istPlatzhalter(String wert) {
        Matcher marke = EigenesHtmlEinsetzer.MARKE.matcher(wert);
        return marke.matches() && SignaturPlatzhalter.ausName(marke.group(1)).isPresent();
    }
}
