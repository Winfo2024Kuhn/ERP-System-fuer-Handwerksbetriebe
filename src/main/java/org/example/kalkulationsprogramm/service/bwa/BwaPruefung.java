package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Eingabeprüfungen der BWA-Endpunkte mit Meldungen in Handwerker-Sprache (HTTP 400/404). */
final class BwaPruefung {

    private BwaPruefung() {
    }

    static int jahr(Integer jahr) {
        if (jahr == null || jahr < 2000 || jahr > 2100) {
            throw ungueltig("Bitte ein Jahr zwischen 2000 und 2100 angeben.");
        }
        return jahr;
    }

    /** {@code null} ist erlaubt (Jahreswerte). */
    static Integer monat(Integer monat) {
        if (monat != null && (monat < 1 || monat > 12)) {
            throw ungueltig("Der Monat muss zwischen 1 und 12 liegen.");
        }
        return monat;
    }

    static BwaDokumentArt art(String wert) {
        BwaDokumentArt art = BwaDokumentArt.lies(wert);
        if (art == null) {
            throw ungueltig("Bitte eine gültige Art wählen.");
        }
        return art;
    }

    static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }

    static ResponseStatusException bwaFehlt() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese BWA gibt es nicht.");
    }
}
