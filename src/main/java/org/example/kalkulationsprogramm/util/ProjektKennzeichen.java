package org.example.kalkulationsprogramm.util;

import org.example.kalkulationsprogramm.domain.Projekt;

/**
 * Auftragsnummer und Kundenname eines Projekts für Anzeigen, die neben dem Bauvorhaben
 * stehen (Zeitbuchungen im PC-Kalender, Zuordnung von Lieferantenrechnungen). Das Frontend
 * baut daraus z. B. „2026/11/09600 – Handlauf Außenbereich (Max Mustermann)“.
 * Leere Werte kommen als {@code null}, damit das Frontend nur eine Lücke kennt. Rein, ohne Spring.
 */
public final class ProjektKennzeichen {

    private ProjektKennzeichen() {
    }

    /** Auftragsnummer des Projekts, ohne Leerraum am Rand; leer oder ohne Projekt {@code null}. */
    public static String auftragsnummer(Projekt projekt) {
        return projekt != null ? leerAlsNull(projekt.getAuftragsnummer()) : null;
    }

    /** Name des Kunden des Projekts; ohne Kunde, leer oder ohne Projekt {@code null}. */
    public static String kunde(Projekt projekt) {
        return projekt != null ? leerAlsNull(projekt.getKunde()) : null;
    }

    private static String leerAlsNull(String wert) {
        if (wert == null || wert.isBlank()) {
            return null;
        }
        return wert.strip();
    }
}
