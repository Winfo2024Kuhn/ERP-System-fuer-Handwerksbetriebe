package org.example.kalkulationsprogramm.service.dokumentbetrag;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.example.kalkulationsprogramm.util.RabattRechner;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Nettobetrag eines Ausgangsdokuments aus seinem {@code positionenJson} – die eine Rechnung dafür
 * im Backend (rein, ohne Spring).
 *
 * <p>Summiert alle nicht-optionalen SERVICE-Blöcke (auch in SECTION_HEADER verschachtelt)
 * inklusive Positions-Rabatt und zieht anschließend den Dokument-Pauschalrabatt ab. Muss
 * deckungsgleich mit {@code helpers.ts#calculateNettoNachRabatt} und {@code RechnungPdfService}
 * rechnen – dieser Wert wird vom Rabatt-Korrekturlauf und vom Betragsnachtrag auch geschrieben,
 * nicht nur angezeigt.</p>
 */
@Slf4j
public final class PositionenNetto {

    private static final ObjectMapper MAPPER = JsonMapper.builderWithJackson2Defaults().build();

    private PositionenNetto() {
    }

    /**
     * @return Nettobetrag (2 Stellen) oder {@code null}, wenn das JSON fehlt, keine Blöcke hat oder
     *         nicht lesbar ist
     */
    public static BigDecimal ausJson(String positionenJson) {
        if (positionenJson == null || positionenJson.isBlank()) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(positionenJson);
            JsonNode blocks = bloecke(root);
            if (blocks == null) {
                return null;
            }
            BigDecimal summe = BigDecimal.ZERO;
            for (JsonNode block : blocks) {
                summe = summe.add(summeServiceBlock(block));
            }
            // Dokument-Pauschalrabatt liegt neben den Bloecken im Wrapper-Objekt
            // ({blocks, globalRabatt, ...}) und gilt auf die gesamte Nettosumme.
            // Rundung MUSS ueber RabattRechner laufen: eine eigene Faktor-Rechnung hier
            // weicht um einen Cent vom PDF ab, und der Korrekturlauf wuerde dann bereits
            // korrekte, festgeschriebene Rechnungen umschreiben.
            summe = summe.setScale(2, RoundingMode.HALF_UP);
            return RabattRechner.nettoNachRabatt(summe, globalRabattProzent(root));
        } catch (Exception e) {
            log.warn("Fehler beim Berechnen des Nettobetrags aus positionenJson: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Dokument-Pauschalrabatt aus dem {@code positionenJson}. Legacy-Dokumente im nackten
     * Array-Format haben ihn nicht.
     *
     * @return Prozentsatz (0-100) oder {@code null}, wenn kein Rabatt hinterlegt ist
     */
    public static BigDecimal globalRabattProzent(String positionenJson) {
        if (positionenJson == null || positionenJson.isBlank()) {
            return null;
        }
        try {
            return globalRabattProzent(MAPPER.readTree(positionenJson));
        } catch (Exception e) {
            return null;
        }
    }

    private static BigDecimal globalRabattProzent(JsonNode root) {
        double rabatt = root.path("globalRabatt").asDouble(0);
        if (rabatt <= 0) {
            return null;
        }
        return BigDecimal.valueOf(Math.min(100d, rabatt));
    }

    private static JsonNode bloecke(JsonNode root) {
        if (root.isArray()) {
            return root;
        }
        if (root.has("blocks") && root.get("blocks").isArray()) {
            return root.get("blocks");
        }
        return null;
    }

    private static BigDecimal summeServiceBlock(JsonNode block) {
        BigDecimal summe = BigDecimal.ZERO;
        String type = block.has("type") ? block.get("type").asString("") : "";

        // Optionale Positionen (Wahl-/Alternativpositionen) zaehlen NICHT zur Nettosumme —
        // genau wie im Editor (helpers.ts#calculateNetto) und im PDF
        // (RechnungPdfService#addSummenBlock).
        if ("SERVICE".equals(type) && !block.path("optional").asBoolean(false)) {
            summe = summe.add(zeile(block));
        }

        if ("SECTION_HEADER".equals(type) && block.has("children") && block.get("children").isArray()) {
            for (JsonNode child : block.get("children")) {
                summe = summe.add(summeServiceBlock(child));
            }
        }
        return summe;
    }

    /**
     * Verbindliche Zeilenregel, identisch im Editor (helpers.ts#serviceLineTotal):
     * {@code round2( round2(menge × preis) × (1 − rabatt/100) )}. Die ERSTE Rundung ist
     * entscheidend: das Frontend rechnet in Doubles und kann ein exaktes x,xx5 nicht darstellen
     * (4,10 × 0,85 = 3.4849999…). Erst wenn beide Seiten auf demselben Cent-Betrag aufsetzen,
     * kommen sie zwingend zum selben Ergebnis.
     */
    private static BigDecimal zeile(JsonNode block) {
        double quantity = block.has("quantity") ? block.get("quantity").asDouble(0) : 0;
        double price = block.has("price") ? block.get("price").asDouble(0) : 0;
        BigDecimal zeile = BigDecimal.valueOf(quantity).multiply(BigDecimal.valueOf(price))
                .setScale(2, RoundingMode.HALF_UP);
        double discount = block.has("discount") ? block.get("discount").asDouble(0) : 0;
        if (discount > 0) {
            BigDecimal faktor = BigDecimal.ONE.subtract(
                    BigDecimal.valueOf(Math.min(100d, discount)).divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP));
            zeile = zeile.multiply(faktor).setScale(2, RoundingMode.HALF_UP);
        }
        return zeile;
    }
}
