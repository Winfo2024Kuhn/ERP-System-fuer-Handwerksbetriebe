package org.example.kalkulationsprogramm.service.offeneposten;

import java.time.LocalDate;
import java.util.Collection;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gemeinsame Eingabegrenzen der Sammel-Endpunkte (Sammelüberweisung, Sammel-Bezahlt): 1 bis 200
 * Rechnungen, gültige IDs, Ausführungsdatum heute bis heute + 90 Tage. Rein; Fehler als 400.
 */
public final class SammelAuswahl {

    public static final int MAX_POSTEN = 200;
    public static final int MAX_TAGE_VORAUS = 90;

    static final String ANZAHL_UNGUELTIG = "Bitte wähle 1 bis 200 Rechnungen aus.";
    static final String DATUM_UNGUELTIG = "Das Ausführungsdatum muss zwischen heute und in 90 Tagen liegen.";
    static final String ID_UNGUELTIG = "Ungültige ID.";

    private SammelAuswahl() {
    }

    public static void pruefeAnzahl(Collection<?> auswahl) {
        if (auswahl == null || auswahl.isEmpty() || auswahl.size() > MAX_POSTEN) {
            throw fehler(ANZAHL_UNGUELTIG);
        }
    }

    public static void pruefeId(Long id) {
        if (id == null || id <= 0) {
            throw fehler(ID_UNGUELTIG);
        }
    }

    public static LocalDate pruefeAusfuehrungsdatum(LocalDate datum, LocalDate heute) {
        if (datum == null || datum.isBefore(heute) || datum.isAfter(heute.plusDays(MAX_TAGE_VORAUS))) {
            throw fehler(DATUM_UNGUELTIG);
        }
        return datum;
    }

    private static ResponseStatusException fehler(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
