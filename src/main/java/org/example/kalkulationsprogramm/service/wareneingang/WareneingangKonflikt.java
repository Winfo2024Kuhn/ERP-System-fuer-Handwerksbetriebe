package org.example.kalkulationsprogramm.service.wareneingang;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** 409 unter {@code /api/wareneingang}: Der Code sagt dem Handy, was es als Nächstes tun kann. */
public class WareneingangKonflikt extends ResponseStatusException {

    /** Werte des Vertrags in docs/WARENEINGANG.md. */
    public enum Code {
        SCHON_KONTROLLIERT, NEU_GELESEN, AUSGESCHALTET, ANDERE_LIEFERUNG,
        /** Gerade gesperrt; gleich noch einmal versuchen. */
        WIRD_GESPEICHERT
    }

    private final Code code;

    public WareneingangKonflikt(Code code, String meldung) {
        super(HttpStatus.CONFLICT, meldung);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
