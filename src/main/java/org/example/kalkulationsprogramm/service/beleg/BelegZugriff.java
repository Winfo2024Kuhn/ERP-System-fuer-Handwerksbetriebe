package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.BelegService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Wer ruft die Beleg-Endpunkte auf, und darf er Belege sehen? Gemeinsam für {@code BelegController}
 * und {@code BelegListeController}: Token-Login (Handy) und Sitzung (PC) löst
 * {@link BelegService#findCaller} an einer Stelle auf, das Recht kommt aus
 * {@link BelegService#darfSehen} (Abteilungsrechte für den Dokumenttyp BELEG).
 */
@Component
@RequiredArgsConstructor
public class BelegZugriff {

    /** Meldung bei fehlendem Recht (HTTP 403). */
    public static final String KEIN_RECHT = "Für Belege fehlt die Berechtigung.";

    private final BelegService belegService;

    /** Aufrufer aus Token (Handy) oder Anmeldung (PC), sonst {@code null}. */
    public Mitarbeiter aufrufer(String token, Authentication auth) {
        return belegService.findCaller(token, auth);
    }

    /** Ohne Aufrufer nie. */
    public boolean darfSehen(Mitarbeiter aufrufer) {
        return aufrufer != null && belegService.darfSehen(aufrufer);
    }

    /**
     * Aufrufer mit Leserecht für Belege.
     *
     * @throws ResponseStatusException 403 mit {@link #KEIN_RECHT}, wenn niemand angemeldet ist oder das Recht fehlt
     */
    public Mitarbeiter mitLeserecht(String token, Authentication auth) {
        Mitarbeiter aufrufer = aufrufer(token, auth);
        if (!darfSehen(aufrufer)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_RECHT);
        }
        return aufrufer;
    }
}
