package org.example.kalkulationsprogramm.service.emailki;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gleiche Meldung für alle E-Mail-Funktionen mit KI, wenn {@code ai.email.enabled=false} gesetzt ist. Das ist nur der Notschalter der
 * abgeschotteten Prod-Kopie; Betriebe schalten die Funktionen unter Einstellungen → KI-Funktionen ein und aus.
 */
public final class EmailKiAbgeschaltet {

    private EmailKiAbgeschaltet() {
    }

    public static ResponseStatusException fehler() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Die KI für E-Mails ist auf diesem Server ausgeschaltet.");
    }
}
