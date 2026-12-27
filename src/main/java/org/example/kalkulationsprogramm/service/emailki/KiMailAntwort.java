package org.example.kalkulationsprogramm.service.emailki;

import org.example.kalkulationsprogramm.util.EmailAiPostProcessor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;

/**
 * Eine Mail aus der Antwort der KI samt ihren Fundstellen.
 *
 * @param email  HTML oder Klartext, noch ungeprüft
 * @param zitate je Nummer des Punktes die Stelle, an der er laut KI steht
 */
public record KiMailAntwort(String email, Map<Integer, String> zitate) {

    /** Liest {@code {"email":…,"punkte":[{"nr":1,"zitat":…}]}}; ist die Antwort kein JSON, gilt sie selbst als Mail. */
    public static KiMailAntwort lies(String antwort, ObjectMapper json) {
        try {
            JsonNode inhalt = json.readTree(EmailAiPostProcessor.stripCodeFences(antwort.strip()));
            if (inhalt != null && (inhalt.has("email") || inhalt.has("text"))) {
                return aus(inhalt);
            }
        } catch (JacksonException e) {
            // Kein JSON: Rohtext. Nicht loggen, der Fehler zitiert die Mail.
        }
        return new KiMailAntwort(antwort, Map.of());
    }

    static KiMailAntwort aus(JsonNode inhalt) {
        Map<Integer, String> zitate = new HashMap<>();
        for (JsonNode punkt : inhalt.path("punkte")) {
            int nr = punkt.path("nr").asInt(0);
            String zitat = punkt.path("zitat").asString("");
            if (nr > 0 && !zitat.isBlank()) {
                zitate.put(nr, zitat);
            }
        }
        String email = inhalt.has("email") ? inhalt.path("email").asString("") : inhalt.path("text").asString("");
        return new KiMailAntwort(email, Map.copyOf(zitate));
    }
}
