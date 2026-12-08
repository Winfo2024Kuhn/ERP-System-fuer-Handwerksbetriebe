package org.example.kalkulationsprogramm.config;

import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.server.ResponseStatusException;

/**
 * Geprüfte Anmeldung der Handy-App für die Adressen unter {@code /api/zeiterfassung/mein/*}: Der Mitarbeiter
 * kommt aus der Anmeldung ({@link MobilePrincipal}), nie aus einem Parameter der Adresse.
 *
 * <p>{@link #gepruefterCode()} liefert den Code, den {@link MobileTokenAuthenticationFilter} für genau diese
 * Anfrage geprüft hat, damit die bestehenden Dienste (die noch mit dem Code suchen) unverändert weiterlaufen.
 * Ohne Handy-Anmeldung (z. B. reine Büro-Sitzung) antwortet die Adresse mit 403.
 */
public final class HandyAnmeldung {

    static final String NUR_HANDY = "Nur in der Handy-App verfügbar.";

    private HandyAnmeldung() {
    }

    /** Mitarbeiter-ID der Handy-Anmeldung; 403, wenn die Anfrage nicht von der Handy-App kommt. */
    public static Long mitarbeiterId() {
        MobilePrincipal handy = MobilePrincipal.current();
        if (handy == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, NUR_HANDY);
        }
        return handy.mitarbeiterId();
    }

    /** Vom Filter geprüfter Anmelde-Code dieser Anfrage; 403 ohne Handy-Anmeldung. */
    public static String gepruefterCode() {
        mitarbeiterId();
        RequestAttributes anfrage = RequestContextHolder.getRequestAttributes();
        Object code = anfrage == null ? null
                : anfrage.getAttribute(MobileTokenAuthenticationFilter.GEPRUEFTER_CODE, RequestAttributes.SCOPE_REQUEST);
        if (!(code instanceof String text) || text.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, NUR_HANDY);
        }
        return text;
    }
}
