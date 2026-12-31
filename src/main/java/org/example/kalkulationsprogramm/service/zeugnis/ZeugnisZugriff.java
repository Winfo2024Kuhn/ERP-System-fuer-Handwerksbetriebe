package org.example.kalkulationsprogramm.service.zeugnis;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Rechte für alles unter {@code /api/werkstoffzeugnisse}: 401 ohne Anmeldung, 403 ohne Recht auf Zeugnisse. */
@Component
@RequiredArgsConstructor
public class ZeugnisZugriff {

    private final LieferantDokumentZugriffService zugriff;
    private final AngemeldeterMitarbeiterService angemeldet;

    public ZeugnisSicht sicht(Authentication auth) {
        var typen = zugriff.sichtbareTypen(null, auth).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED, AngemeldeterMitarbeiterService.NICHT_ANGEMELDET));
        if (!typen.contains(LieferantDokumentTyp.WERKSTOFFZEUGNIS)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Du darfst keine Werkstoffzeugnisse sehen.");
        }
        return new ZeugnisSicht(typen, angemeldet.handelnderMitarbeiter(auth).isPresent());
    }
}
