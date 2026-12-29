package org.example.kalkulationsprogramm.service.dateistaende;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Meldungen an den Nutzer rund um frühere Stände. */
final class StaendeFehler {

    private StaendeFehler() {
    }

    static ResponseStatusException dateiUnbekannt() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Diese Datei gibt es nicht mehr. Lade die Seite neu.");
    }

    static ResponseStatusException standUnbekannt() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Diesen Stand gibt es nicht mehr. Lade die Seite neu.");
    }

    static ResponseStatusException dateiFehlt() {
        return konflikt("Die Datei fehlt im Datei-Ordner. Leg sie dort wieder ab oder lade sie neu hoch.");
    }

    static ResponseStatusException geradeGeaendert() {
        return konflikt("Die Datei wird gerade geändert. Warte kurz und versuch es noch einmal.");
    }

    static ResponseStatusException nochOffen(String programm) {
        return konflikt("Die Datei ist noch in " + programm + " geöffnet. Schließ sie überall und versuch es noch einmal.");
    }

    static ResponseStatusException wirdBearbeitet() {
        return konflikt("Die Stände dieser Datei werden gerade gesichert. Warte kurz und versuch es noch einmal.");
    }

    static ResponseStatusException keinPlatz() {
        return konflikt("Auf dem Server ist zu wenig Platz frei. Es wurde nichts geändert.");
    }

    static ResponseStatusException nichtLesbar() {
        return konflikt("Die Datei lässt sich gerade nicht lesen. Schließ sie überall und versuch es noch einmal.");
    }

    static ResponseStatusException nichtErsetzbar() {
        return konflikt("Die Datei lässt sich gerade nicht ersetzen. Schließ sie überall und versuch es noch einmal.");
    }

    static ResponseStatusException standBeschaedigt() {
        return konflikt("Dieser Stand ist beschädigt. Nimm einen anderen Stand.");
    }

    private static ResponseStatusException konflikt(String meldung) {
        return new ResponseStatusException(HttpStatus.CONFLICT, meldung);
    }
}
