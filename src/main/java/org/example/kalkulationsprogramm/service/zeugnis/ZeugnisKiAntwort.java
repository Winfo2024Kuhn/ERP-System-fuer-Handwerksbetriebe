package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.pdf.PdfSeitenAuswahl;
import org.example.kalkulationsprogramm.util.HtmlKlartext;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Frage an die KI, wo in der PDF welches Zeugnis steht, und ihre Antwort. Die Antwort ist eine unsichere Eingabe:
 * Stimmt eine Seitenangabe nicht, gilt sie als Ganzes nicht; Texte werden gekürzt, unbekannte Zeilennummern fallen weg.
 */
record ZeugnisKiAntwort(List<Gelesen> teile) {

    static final int MAX_TEILE = 60;
    static final String OHNE_NAMEN = "Werkstoffzeugnis";
    private static final int MAX_FELD = 100;
    private static final Pattern STEUERZEICHEN = Pattern.compile("\\p{Cntrl}++");

    /**
     * @param seiten aufsteigend, nie leer
     * @param zeilen Nummern der genannten Zeilen, ab 1
     */
    record Gelesen(List<Integer> seiten, ZeugnisMerkmale merkmale, String art, List<Integer> zeilen,
            boolean unsicher) {
    }

    static String frage(List<ZeugnisMerkmale> zeilen, int seitenGesamt) {
        StringBuilder liste = new StringBuilder();
        for (int i = 0; i < zeilen.size(); i++) {
            ZeugnisMerkmale m = zeilen.get(i);
            liste.append(i + 1).append(": ").append(Stream.of(m.getBezeichnung(), m.getWerkstoff(), m.getCharge(),
                    m.getAbmessung()).filter(t -> t != null && !t.isBlank()).collect(Collectors.joining(" | ")))
                    .append('\n');
        }
        return """
                Diese PDF hat %d Seiten und enthält Werkstoffzeugnisse (Abnahmeprüfzeugnisse) eines Stahlhändlers.
                Sag mir, auf welchen Seiten welches Zeugnis steht. Antworte NUR mit JSON:
                {"zeugnisse":[{"seiten":"1-2","bezeichnung":"Flachstahl 50x5 S235JR","art":"3.1","werkstoff":"S235JR",
                "charge":"123456","abmessung":"50x5","zeilen":[1],"unsicher":false}]}

                Regeln:
                - Trenne nach Erzeugnis, Werkstoff und Charge.
                - Mehrere Seiten desselben Zeugnisses bleiben zusammen.
                - Steht auf einem Zeugnis mehr als eine Charge oder Abmessung, ist es EIN Eintrag mit mehreren zeilen.
                - seiten: ab 1 gezählt, z. B. "3", "3-4" oder "3,5". Eine Seite darf bei mehreren Zeugnissen stehen.
                - Deckblätter und Seiten ohne Zeugnis lässt du weg.
                - art: Art der Bescheinigung nach EN 10204, z. B. "3.1", sonst null.
                - zeilen: Nummern aus der Liste unten, die zu diesem Zeugnis gehören.
                - unsicher: true, wenn du dir bei Seiten oder zeilen nicht sicher bist.
                - Fehlt ein Wert, null. Erfinde nichts.

                Schon gelesene Zeilen:
                %s""".formatted(seitenGesamt, liste.isEmpty() ? "(keine)" : liste);
    }

    /** @return leer, wenn die Antwort unbrauchbar ist */
    static Optional<ZeugnisKiAntwort> lies(ObjectMapper mapper, String json, int seitenGesamt, int zeilenAnzahl) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode liste = mapper.readTree(json).path("zeugnisse");
            if (!liste.isArray() || liste.isEmpty() || liste.size() > MAX_TEILE) {
                return Optional.empty();
            }
            List<Gelesen> teile = new ArrayList<>();
            for (JsonNode teil : liste) {
                List<Integer> seiten = PdfSeitenAuswahl.lies(teil.path("seiten").asString(""), seitenGesamt,
                        ZeugnisTeil.MAX_SEITENTEXT);
                if (seiten.isEmpty()) {
                    return Optional.empty();
                }
                teile.add(new Gelesen(seiten, merkmale(teil), text(teil, "art", ZeugnisTeil.MAX_ART),
                        zeilen(teil.path("zeilen"), zeilenAnzahl), teil.path("unsicher").asBoolean(false)));
            }
            return Optional.of(new ZeugnisKiAntwort(List.copyOf(teile)));
        } catch (JacksonException | UngueltigeEingabeException e) {
            return Optional.empty();
        }
    }

    private static ZeugnisMerkmale merkmale(JsonNode teil) {
        String name = text(teil, "bezeichnung", ZeugnisTeil.MAX_BEZEICHNUNG);
        return new ZeugnisMerkmale(name == null ? OHNE_NAMEN : name, null, text(teil, "werkstoff", MAX_FELD),
                text(teil, "charge", MAX_FELD), text(teil, "abmessung", MAX_FELD), null, null);
    }

    private static List<Integer> zeilen(JsonNode liste, int anzahl) {
        Set<Integer> nummern = new LinkedHashSet<>();
        for (JsonNode n : liste) {
            if (n.isInt() && n.intValue() >= 1 && n.intValue() <= anzahl) {
                nummern.add(n.intValue());
            }
        }
        return List.copyOf(nummern);
    }

    private static String text(JsonNode teil, String feld, int max) {
        JsonNode wert = teil.path(feld);
        if (!wert.isValueNode() || wert.isNull()) {
            return null;
        }
        String text = STEUERZEICHEN.matcher(HtmlKlartext.zuText(wert.asString(""))).replaceAll(" ").strip();
        if (text.isEmpty()) {
            return null;
        }
        return text.length() > max ? text.substring(0, max).strip() : text;
    }
}
