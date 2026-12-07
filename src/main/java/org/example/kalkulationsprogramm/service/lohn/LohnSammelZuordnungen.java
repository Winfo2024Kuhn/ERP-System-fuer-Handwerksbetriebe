package org.example.kalkulationsprogramm.service.lohn;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Liest das Multipart-Feld {@code zuordnungen} der Sammel-Ablage, einen JSON-Text wie
 * {@code [{"mitarbeiterId": 7, "seiten": "1", "bruttolohn": 2879.80}]}. Tolerant bei der Form der Werte
 * (Bruttolohn als Zahl oder Text), streng bei der Menge: 1 bis {@value #MAX_EINTRAEGE} Einträge, Text
 * höchstens {@value #MAX_ZEICHEN} Zeichen. Geprüft werden hier nur Form und Mitarbeiter-ID; Seiten und
 * Bruttolohn prüft {@link LohnSammelAblage} mit den gemeinsamen Regeln.
 */
final class LohnSammelZuordnungen {

    static final int MAX_EINTRAEGE = 200;
    static final int MAX_ZEICHEN = 100_000;

    static final String KEINE = "Bitte mindestens einen Mitarbeiter zuordnen.";
    static final String ZU_VIELE = "Höchstens " + MAX_EINTRAEGE + " Mitarbeiter auf einmal zuordnen.";
    static final String UNLESBAR = "Die Zuordnung konnte nicht gelesen werden. Bitte die Seite neu laden.";

    /**
     * Eine Zeile der Zuordnung.
     *
     * @param seiten     Seitenangabe roh, ungeprüft
     * @param bruttolohn {@code null}, wenn er fehlt oder kein Betrag ist
     */
    record Eintrag(long mitarbeiterId, String seiten, BigDecimal bruttolohn) {
    }

    private LohnSammelZuordnungen() {
    }

    static List<Eintrag> lies(String text, ObjectMapper objectMapper) {
        if (text == null || text.isBlank()) {
            throw new UngueltigeEingabeException(KEINE);
        }
        if (text.length() > MAX_ZEICHEN) {
            throw new UngueltigeEingabeException(ZU_VIELE);
        }
        JsonNode liste;
        try {
            liste = objectMapper.readTree(text);
        } catch (JacksonException e) {
            throw new UngueltigeEingabeException(UNLESBAR);
        }
        if (liste == null || !liste.isArray()) {
            throw new UngueltigeEingabeException(UNLESBAR);
        }
        if (liste.isEmpty()) {
            throw new UngueltigeEingabeException(KEINE);
        }
        if (liste.size() > MAX_EINTRAEGE) {
            throw new UngueltigeEingabeException(ZU_VIELE);
        }
        List<Eintrag> eintraege = new ArrayList<>();
        for (JsonNode zeile : liste) {
            if (!zeile.isObject()) {
                throw new UngueltigeEingabeException(UNLESBAR);
            }
            eintraege.add(new Eintrag(mitarbeiterId(zeile.path("mitarbeiterId")), seiten(zeile.path("seiten")),
                    brutto(zeile.path("bruttolohn"))));
        }
        return eintraege;
    }

    private static long mitarbeiterId(JsonNode id) {
        if (!id.isIntegralNumber() || !id.canConvertToLong() || id.asLong() <= 0) {
            throw new UngueltigeEingabeException(LohnMonatEingabe.MITARBEITER_FEHLT);
        }
        return id.asLong();
    }

    private static String seiten(JsonNode seiten) {
        return seiten.isString() || seiten.isNumber() ? seiten.asString() : null;
    }

    private static BigDecimal brutto(JsonNode betrag) {
        if (betrag.isNumber()) {
            return betrag.decimalValue();
        }
        if (betrag.isString()) {
            try {
                return new BigDecimal(betrag.asString().strip());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
