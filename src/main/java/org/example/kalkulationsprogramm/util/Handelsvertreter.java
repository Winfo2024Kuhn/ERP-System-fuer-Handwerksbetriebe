package org.example.kalkulationsprogramm.util;

import java.util.Locale;

/**
 * Regel „Ist dieser Ansprechpartner ein Handelsvertreter?“ – an genau einer Stelle.
 *
 * <p>Ein Handelsvertreter arbeitet meist für mehrere Lieferanten und schreibt von der Domain seiner
 * eigenen Agentur. Seine Adresse zählt deshalb nur genau, nie mit ihrer Domain: weder bei der
 * Mail-Zuordnung ({@code LieferantEmailResolver}) noch bei der rückwirkenden Zuordnung noch in der
 * Endungs-Auswahl ({@code GET /api/lieferanten/{id}/email-domains}).</p>
 *
 * <p>Erkannt wird das am freien Text „Aufgabe“: enthält er „vertret“ (ohne Groß-/Kleinschreibung).
 * Das trifft die bei der Umstellung (Migration V450) übernommenen „Vertreter“ sowie
 * „Handelsvertreter“ und „Vertretung“.</p>
 */
public final class Handelsvertreter {

    private static final String KENNWORT = "vertret";

    private Handelsvertreter() {
    }

    public static boolean istVertreter(String aufgabe) {
        return aufgabe != null && aufgabe.toLowerCase(Locale.ROOT).contains(KENNWORT);
    }
}
