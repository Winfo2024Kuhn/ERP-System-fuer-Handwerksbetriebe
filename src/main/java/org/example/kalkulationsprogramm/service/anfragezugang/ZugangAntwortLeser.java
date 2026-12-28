package org.example.kalkulationsprogramm.service.anfragezugang;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;

/**
 * Prüft die Antworten des Freigabe-Dienstes. Sie sind fremde Eingaben: Adresse und Datum müssen stimmen, sonst
 * gilt die ganze Antwort als unbrauchbar ({@link ZugangDienstException}).
 */
@Slf4j
final class ZugangAntwortLeser {

    private static final int MAX_VERZOEGERUNG_MINUTEN = 60;

    private ZugangAntwortLeser() {
    }

    /** Abgelaufene Einträge zählen als nicht frei. */
    static ZugangStand stand(JsonNode antwort, LocalDate heute) {
        JsonNode eintraege = antwort.path("zugaenge");
        if (!eintraege.isArray()) {
            throw unbrauchbar("zugaenge fehlt");
        }
        Map<String, LocalDate> freiBis = new HashMap<>();
        for (JsonNode eintrag : eintraege) {
            String email = eintrag.path("email").asString("");
            if (email.isEmpty()) {
                throw unbrauchbar("Eintrag ohne email");
            }
            if (!istFrei(eintrag)) {
                continue;
            }
            LocalDate bis = datum(eintrag);
            if (!bis.isBefore(heute)) {
                freiBis.put(ZugangStand.schluessel(email), bis);
            }
        }
        return new ZugangStand(freiBis);
    }

    static ZugangFreigabe freigabe(JsonNode antwort, String email, LocalDate heute) {
        pruefeAdresse(antwort, email);
        if (!istFrei(antwort)) {
            throw unbrauchbar("frei ist nicht true");
        }
        LocalDate bis = datum(antwort);
        if (bis.isBefore(heute)) {
            throw unbrauchbar("gueltigBis liegt in der Vergangenheit");
        }
        JsonNode mail = antwort.path("mail");
        return new ZugangFreigabe(bis, mail.isMissingNode() || mail.isNull() ? null
                : new ZugangFreigabe.Mail(mail.path("betreff").asString(""), mail.path("html").asString(""),
                        verzoegerung(mail.path("verzoegerungMinuten"))));
    }

    /** Ein unbrauchbarer Wert soll nicht die ganze Freigabe kippen: Dann geht die Mail sofort raus. */
    private static int verzoegerung(JsonNode wert) {
        if (wert.isMissingNode() || wert.isNull()) {
            return 0;
        }
        if (wert.isIntegralNumber() && wert.canConvertToInt()) {
            int minuten = wert.asInt(0);
            if (minuten >= 0 && minuten <= MAX_VERZOEGERUNG_MINUTEN) {
                return minuten;
            }
        }
        log.warn("Freigabe-Dienst: verzoegerungMinuten ist keine ganze Zahl von 0 bis {}, die Mail geht sofort raus.",
                MAX_VERZOEGERUNG_MINUTEN);
        return 0;
    }

    static void pruefeEntzogen(JsonNode antwort, String email) {
        pruefeAdresse(antwort, email);
        JsonNode frei = antwort.path("frei");
        if (!frei.isBoolean() || istFrei(antwort)) {
            throw unbrauchbar("frei ist nicht false");
        }
    }

    private static boolean istFrei(JsonNode eintrag) {
        return eintrag.path("frei").asBoolean(false);
    }

    private static void pruefeAdresse(JsonNode antwort, String email) {
        if (!antwort.path("email").asString("").equalsIgnoreCase(email)) {
            throw unbrauchbar("email passt nicht zur Anfrage");
        }
    }

    private static LocalDate datum(JsonNode eintrag) {
        JsonNode wert = eintrag.path("gueltigBis");
        String text = wert.isString() ? wert.asString("") : "";
        // Genau JJJJ-MM-TT: LocalDate nähme sonst auch „+999999999-12-31“.
        if (text.length() != 10) {
            throw unbrauchbar("gueltigBis ist kein Datum");
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw unbrauchbar("gueltigBis ist kein Datum");
        }
    }

    /** @param grund fester Text, nie ein Wert aus der Antwort */
    private static ZugangDienstException unbrauchbar(String grund) {
        log.warn("Freigabe-Dienst: Antwort unbrauchbar ({})", grund);
        return new ZugangDienstException("Antwort unbrauchbar: " + grund);
    }
}
