package org.example.kalkulationsprogramm.controller;

import java.util.Set;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

/** Gemeinsame Zugriffsprüfung der kleineren Endpunkte unter {@code /api/bestellungen-uebersicht}. */
final class BestellungsZugriff {

    private BestellungsZugriff() {
    }

    /**
     * Der Aufrufer muss alle genannten Dokumente sehen dürfen. Fehlt eines, klingt die Antwort genauso, damit sie
     * nicht verrät, ob es die ID gibt.
     *
     * @return die Dokumentarten, die der Aufrufer sehen darf
     * @throws ResponseStatusException 401 ohne Anmeldung, 404 bei fehlendem oder nicht sichtbarem Dokument
     */
    static Set<LieferantDokumentTyp> pruefe(LieferantDokumentZugriffService zugriff, Authentication auth,
            Long... dokumentIds) {
        var sichtbareTypen = zugriff.sichtbareTypen(null, auth).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bitte melde dich an."));
        for (Long id : dokumentIds) {
            if (!zugriff.istSichtbar(id, sichtbareTypen)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Den Beleg gibt es nicht mehr.");
            }
        }
        return sichtbareTypen;
    }

    static Long benutzerId(Authentication auth) {
        return auth != null && auth.getPrincipal() instanceof FrontendUserPrincipal principal ? principal.getId() : null;
    }
}
