package org.example.kalkulationsprogramm.service;

import org.springframework.util.StringUtils;

/**
 * Trennt eine freie Anschrift-Eingabe der Website wie „Kleistraße 11, 97072 Würzburg" in Straße, PLZ
 * und Ort. Best-Effort: passt das Format nicht, landet alles in {@code strasse}.
 */
record AnfrageFunnelAdresse(String strasse, String plz, String ort) {

    static AnfrageFunnelAdresse parse(String anschrift) {
        if (!StringUtils.hasText(anschrift)) {
            return new AnfrageFunnelAdresse(null, null, null);
        }
        String[] teile = anschrift.split(",", 2);
        String strasse = teile[0].trim();
        if (teile.length < 2) {
            return new AnfrageFunnelAdresse(emptyToNull(strasse), null, null);
        }
        String rest = teile[1].trim();
        int spaceIdx = rest.indexOf(' ');
        if (spaceIdx < 0) {
            return new AnfrageFunnelAdresse(emptyToNull(strasse), null, emptyToNull(rest));
        }
        String maybePlz = rest.substring(0, spaceIdx).trim();
        String maybeOrt = rest.substring(spaceIdx + 1).trim();
        if (maybePlz.matches("\\d{4,5}")) {
            return new AnfrageFunnelAdresse(emptyToNull(strasse), emptyToNull(maybePlz), emptyToNull(maybeOrt));
        }
        return new AnfrageFunnelAdresse(emptyToNull(strasse), null, emptyToNull(rest));
    }

    private static String emptyToNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }
}
