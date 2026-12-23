package org.example.kalkulationsprogramm.service.nummern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Meldungen der Nummernvergabe als 400 mit Klartext. {@link ResponseStatusException}, weil die
 * Projekt-Endpunkte nur diese mit Meldung weiterreichen.
 */
public final class NummernFehler {

    public static final String KUNDE_FEHLT = "Bitte zuerst einen Kunden auswählen.";
    static final String KUNDENNUMMER_FEHLT =
            "Der Kunde hat noch keine Kundennummer. Bitte trage sie beim Kunden ein, sie steht in der neuen Nummer.";

    private NummernFehler() {
    }

    static ResponseStatusException kundeFehlt() {
        return meldung(KUNDE_FEHLT);
    }

    static ResponseStatusException meldung(String text) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, text);
    }
}
