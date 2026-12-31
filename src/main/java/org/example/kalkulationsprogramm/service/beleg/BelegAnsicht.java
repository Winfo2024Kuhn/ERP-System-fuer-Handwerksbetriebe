package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

import java.util.Locale;

/**
 * Listen der Seiten „Kasse“ und „Belege“. Welche Belege wohin gehören, sagen {@link BelegPlatz} und die Abfragen
 * {@code findeUngeprueft}, {@code findeKassenbons} und {@code findeOhneDatum} im {@code BelegRepository}. Das
 * Kassenbuch hat eigene Endpunkte.
 */
public enum BelegAnsicht {
    /** Bar bezahlt und noch nicht geprüft: wartet unter „Kasse“. */
    BAR,
    /** Noch nicht geprüfte Rechnungen und andere Papiere vom Lieferanten, nicht bar. */
    RECHNUNGEN,
    /** Noch nicht geprüfte Kassenbons, nicht bar. */
    BONS,
    /** Geprüfte Belege, die weder in der Kasse noch bei den Rechnungen stehen. */
    KASSENBONS,
    /** Ohne Belegdatum, geprüft oder nicht, bar oder nicht: hält den Monatsabschluss auf. */
    OHNEDATUM;

    static final String UNBEKANNT = "Diese Ansicht gibt es nicht. Erlaubt sind bar, rechnungen, bons, kassenbons und "
            + "ohnedatum.";

    /** Groß-/Kleinschreibung egal; Unbekanntes und Leeres → {@link UngueltigeEingabeException} (HTTP 400). */
    static BelegAnsicht aus(String text) {
        return switch (text == null ? "" : text.trim().toLowerCase(Locale.ROOT)) {
            case "bar" -> BAR;
            case "rechnungen" -> RECHNUNGEN;
            case "bons" -> BONS;
            case "kassenbons" -> KASSENBONS;
            case "ohnedatum" -> OHNEDATUM;
            default -> throw new UngueltigeEingabeException(UNBEKANNT);
        };
    }
}
