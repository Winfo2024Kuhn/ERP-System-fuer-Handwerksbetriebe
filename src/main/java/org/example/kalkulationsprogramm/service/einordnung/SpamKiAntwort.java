package org.example.kalkulationsprogramm.service.einordnung;

import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.service.einordnung.SpamKiUrteil.KiKategorie;

import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Liest die Antwort der KI-Prüfung streng (Schutz gegen Prompt-Injection über den Mailinhalt): Erlaubt
 * ist genau ein JSON-Objekt mit den Feldern {@code kategorie} ({@code SPAM}, {@code NEWSLETTER} oder
 * {@code ECHT}) und {@code sicher} (Wahrheitswert) – sonst nichts. Alles andere ist keine verwertbare
 * Antwort ({@link Optional#empty()}), die Mail bleibt dann mit „Vielleicht Spam“ im Posteingang. Rein,
 * ohne Spring.
 */
public final class SpamKiAntwort {

    /** Längere Antworten werden gar nicht erst gelesen (die erwartete ist rund 40 Zeichen lang). */
    static final int MAX_LAENGE = 500;

    private static final Set<String> FELDER = Set.of("kategorie", "sicher");
    /** Streng: kein Text hinter dem Objekt, keine doppelten Felder. */
    private static final JsonMapper JSON = JsonMapper.builderWithJackson2Defaults()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    private SpamKiAntwort() {
    }

    public static Optional<SpamKiUrteil> lies(String antwort) {
        if (antwort == null || antwort.length() > MAX_LAENGE) {
            return Optional.empty();
        }
        JsonNode knoten;
        try {
            knoten = JSON.readTree(ohneCodeblock(antwort.strip()));
        } catch (JacksonException e) {
            return Optional.empty();
        }
        if (knoten == null || !knoten.isObject() || !FELDER.equals(Set.copyOf(knoten.propertyNames()))) {
            return Optional.empty();
        }
        JsonNode kategorie = knoten.get("kategorie");
        JsonNode sicher = knoten.get("sicher");
        if (!kategorie.isString() || !sicher.isBoolean()) {
            return Optional.empty();
        }
        return kategorie(kategorie.asString("")).map(k -> new SpamKiUrteil(k, sicher.asBoolean(false)));
    }

    private static Optional<KiKategorie> kategorie(String wert) {
        for (KiKategorie k : KiKategorie.values()) {
            if (k.name().equals(wert)) {
                return Optional.of(k);
            }
        }
        return Optional.empty();
    }

    /** Manche Modelle setzen das JSON trotz JSON-Modus in {@code ```json … ```}. */
    private static String ohneCodeblock(String text) {
        if (!text.startsWith("```") || !text.endsWith("```") || text.length() < 6) {
            return text;
        }
        String innen = text.substring(3, text.length() - 3);
        int zeilenende = innen.indexOf('\n');
        return zeilenende >= 0 ? innen.substring(zeilenende + 1) : innen;
    }
}
