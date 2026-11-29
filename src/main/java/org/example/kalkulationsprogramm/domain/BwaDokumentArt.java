package org.example.kalkulationsprogramm.domain;

/**
 * Was für ein Papier vom Steuerberater eine BWA-Datei ist. Nur die Summen- und Saldenliste
 * enthält jede Buchung je Konto und zählt für den Stundensatz-Rechner.
 */
public enum BwaDokumentArt {
    /** Summen- und Saldenliste: zählt für den Stundensatz. */
    SUMMEN_SALDEN,
    /** BWA-Kurzbericht, Vorjahresvergleich u. Ä.: wird aufbewahrt, zählt nicht. */
    AUSWERTUNG,
    /** Nicht erkannt: zählt nicht, bis der Nutzer die Art von Hand setzt. */
    UNBEKANNT;

    /** {@code null} bei leerem oder unbekanntem Wert. */
    public static BwaDokumentArt lies(String name) {
        if (name == null) {
            return null;
        }
        for (BwaDokumentArt art : values()) {
            if (art.name().equals(name.strip())) {
                return art;
            }
        }
        return null;
    }
}
