package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/**
 * Filter der Mitarbeiter-Übersicht ({@link MitarbeiterSeiten}). Alle Angaben sind optional und lassen sich kombinieren.
 *
 * @param suche       Freitext über Vorname, Nachname, „Vorname Nachname“ und E-Mail; leer = alle
 * @param abteilungId nur Personen, die (u. a.) dieser Abteilung angehören; {@code null} = alle Abteilungen.
 *                    Werte ≤ 0 sind keine Abteilung → {@link UngueltigeEingabeException} (HTTP 400)
 * @param aktiv       {@code true} = nur aktive, {@code false} = nur nicht aktive (ausgeschiedene), {@code null} = alle
 */
public record MitarbeiterFilter(String suche, Long abteilungId, Boolean aktiv) {

    /** Ohne Suche und ohne Filter: alle Menschen, auch ausgeschiedene. */
    public static final MitarbeiterFilter ALLE = new MitarbeiterFilter(null, null, null);

    public MitarbeiterFilter {
        if (abteilungId != null && abteilungId <= 0) {
            throw new UngueltigeEingabeException("Ungültige Abteilung.");
        }
    }
}
