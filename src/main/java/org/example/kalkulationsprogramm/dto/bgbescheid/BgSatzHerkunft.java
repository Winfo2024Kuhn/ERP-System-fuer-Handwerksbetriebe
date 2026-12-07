package org.example.kalkulationsprogramm.dto.bgbescheid;

import java.math.BigDecimal;

/**
 * Ein BG-Satz samt Herkunft – so geht er auch an die Oberfläche ({@code GET /api/firma/bg-satz} der
 * Unfallversicherung, {@code bgSatz} des Stundensatz-Rechners).
 *
 * @param prozent      Satz in Prozent (Bescheid: 4 Nachkommastellen)
 * @param quelle       woher der Satz kommt
 * @param bescheidJahr Jahr des Bescheids, nur bei {@link BgSatzQuelle#BESCHEID}, sonst {@code null}
 * @param gewerkName   Name des Gewerks, nur bei {@link BgSatzQuelle#GEWERK}, sonst {@code null}
 */
public record BgSatzHerkunft(BigDecimal prozent, BgSatzQuelle quelle, Integer bescheidJahr, String gewerkName) {

    public static BgSatzHerkunft bescheid(BigDecimal prozent, int jahr) {
        return new BgSatzHerkunft(prozent, BgSatzQuelle.BESCHEID, jahr, null);
    }

    public static BgSatzHerkunft eigenerSatz(BigDecimal prozent) {
        return new BgSatzHerkunft(prozent, BgSatzQuelle.EIGENER_SATZ, null, null);
    }

    public static BgSatzHerkunft gewerk(BigDecimal prozent, String gewerkName) {
        return new BgSatzHerkunft(prozent, BgSatzQuelle.GEWERK, null, gewerkName);
    }

    public static BgSatzHerkunft keiner() {
        return new BgSatzHerkunft(BigDecimal.ZERO, BgSatzQuelle.KEINER, null, null);
    }
}
