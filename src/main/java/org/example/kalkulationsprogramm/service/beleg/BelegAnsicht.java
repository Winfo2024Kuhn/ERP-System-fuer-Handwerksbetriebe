package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

import java.util.Locale;

/**
 * Reiter der Belegliste auf der Seite „Belege &amp; Kasse“. Welche Belege in welche Ansicht
 * gehören, entscheidet die Abfrage {@code BelegRepository.findeListe} anhand der beiden Schalter.
 * Der Kassenbuch-Reiter hat eigene Endpunkte und keine Ansicht hier.
 */
public enum BelegAnsicht {
    /** Noch nicht geprüft: Status {@code NEU}. */
    EINGANG(true, false),
    /** Alles außer verworfenen Belegen. */
    ALLE(false, true);

    static final String UNBEKANNT = "Unbekannte Ansicht. Erlaubt sind eingang und alle.";

    private final boolean nurNeue;
    private final boolean ohneVerworfene;

    BelegAnsicht(boolean nurNeue, boolean ohneVerworfene) {
        this.nurNeue = nurNeue;
        this.ohneVerworfene = ohneVerworfene;
    }

    /** Groß-/Kleinschreibung egal, leer = {@link #ALLE}; Unbekanntes → {@link UngueltigeEingabeException} (HTTP 400). */
    static BelegAnsicht aus(String text) {
        if (text == null || text.isBlank()) {
            return ALLE;
        }
        return switch (text.trim().toLowerCase(Locale.ROOT)) {
            case "eingang" -> EINGANG;
            case "alle" -> ALLE;
            default -> throw new UngueltigeEingabeException(UNBEKANNT);
        };
    }

    boolean nurNeue() {
        return nurNeue;
    }

    boolean ohneVerworfene() {
        return ohneVerworfene;
    }
}
