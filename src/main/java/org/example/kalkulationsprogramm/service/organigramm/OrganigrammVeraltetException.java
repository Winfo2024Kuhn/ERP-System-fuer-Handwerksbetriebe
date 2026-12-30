package org.example.kalkulationsprogramm.service.organigramm;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Jemand hat gespeichert, seit der Browser geladen hat: Erneut senden hilft nicht, nur neu laden. */
public class OrganigrammVeraltetException extends ResponseStatusException {

    public OrganigrammVeraltetException() {
        super(HttpStatus.CONFLICT,
                "Das Organigramm wurde inzwischen an anderer Stelle gespeichert. Lade es neu, dann siehst du den aktuellen Stand.");
    }
}
