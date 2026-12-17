package org.example.kalkulationsprogramm.domain;

import java.util.Locale;

/**
 * Art eines Kunden. Steuert, welche Steuerangaben am Kunden stehen und in die E-Rechnung gehen:
 * Firmen haben eine USt-IdNr. (BT-48), öffentliche Auftraggeber (Stadt, Gemeinde, Landkreis,
 * Schule …) zusätzlich eine Leitweg-ID (BT-10, Pflicht für Rechnungen an Behörden).
 * Prüfregeln: {@code util/kunde/KundenSteuerAngaben}.
 */
public enum KundenArt {
    PRIVAT,
    FIRMA,
    OEFFENTLICH;

    /** Liest den Namen ohne Rücksicht auf Groß-/Kleinschreibung; leer oder unbekannt → {@code null}. */
    public static KundenArt ausText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String name = text.trim().toUpperCase(Locale.ROOT);
        for (KundenArt art : values()) {
            if (art.name().equals(name)) {
                return art;
            }
        }
        return null;
    }

    /** Firma oder öffentlicher Auftraggeber: Kunde mit Firmenname statt Personenname. */
    public boolean istGeschaeftskunde() {
        return this != PRIVAT;
    }
}
