package org.example.kalkulationsprogramm.service.signatur;

import java.util.Optional;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Liest und schreibt {@link SignaturDaten} als JSON – beim Lesen tolerant, denn alte Stände kommen aus dem Browser. */
final class SignaturDatenJson {

    private static final ObjectMapper JSON = JsonMapper.builderWithJackson2Defaults().build();

    private SignaturDatenJson() {
    }

    static String schreibe(SignaturDaten daten) {
        return JSON.writeValueAsString(daten);
    }

    /** Unbekannte oder kaputte Felder werden leer; leer, wenn der Text kein JSON-Objekt ist. */
    static Optional<SignaturDaten> lese(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        JsonNode n;
        try {
            n = JSON.readTree(json);
        } catch (JacksonException e) {
            return Optional.empty();
        }
        if (n == null || !n.isObject()) {
            return Optional.empty();
        }
        JsonNode social = n.path("social");
        return Optional.of(SignaturDaten.builder()
                .vorlage(text(n, "vorlage")).name(text(n, "name")).position(text(n, "position")).abteilung(text(n, "abteilung"))
                .firma(text(n, "firma")).telefon(text(n, "telefon")).mobil(text(n, "mobil")).fax(text(n, "fax"))
                .email(text(n, "email")).website(text(n, "website")).adresse(text(n, "adresse")).slogan(text(n, "slogan"))
                .zusatz(text(n, "zusatz")).fotoUrl(text(n, "fotoUrl")).logoUrl(text(n, "logoUrl")).bannerUrl(text(n, "bannerUrl"))
                .bannerLink(text(n, "bannerLink")).akzentfarbe(text(n, "akzentfarbe")).schriftart(text(n, "schriftart"))
                .eigenesHtml(text(n, "eigenesHtml"))
                .social(new SignaturDaten.Social(text(social, "facebook"), text(social, "instagram"),
                        text(social, "linkedin"), text(social, "whatsapp")))
                .build());
    }

    private static String text(JsonNode n, String feld) {
        JsonNode wert = n.path(feld);
        return wert.isString() ? wert.asString("") : null;
    }
}
