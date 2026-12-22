package org.example.kalkulationsprogramm.service.offeneposten;

import java.util.function.Function;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.FrontendUserProfileService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Die Rechte „Rechnungen genehmigen“ und „Rechnungen sehen“ (Abteilungs-Haken) für Eingangsrechnungen.
 * Eine Stelle für Offene Posten (Liste, Genehmigen), Sammelüberweisung und das Bestätigen von
 * Lieferanten-Bankverbindungen.
 *
 * <p>Genehmigen und Bankverbindungen bestätigen braucht „genehmigen“ ({@link #pruefeGenehmigen}). Für die
 * Sammelüberweisung reicht eines der beiden Rechte ({@link #pruefeSehenOderGenehmigen}): Der Meister
 * genehmigt die Rechnung, die Buchhaltung überweist sie.
 *
 * <p>Der Mitarbeiter kommt aus dem Handy-Anmeldecode ({@code X-Auth-Token}, nur aktive) oder aus der
 * PC-Anmeldung (Profil → Mitarbeiter). Ohne Mitarbeiter gibt es kein Recht.
 */
@Component
@RequiredArgsConstructor
public class RechnungsGenehmigungRecht {

    /** 403-Meldung für alle Aktionen, die das Recht „Rechnungen genehmigen“ brauchen. */
    public static final String KEIN_RECHT = "Das dürfen nur Mitarbeiter, die Rechnungen genehmigen dürfen.";

    /** 403-Meldung der Sammelüberweisung, wenn weder „sehen“ noch „genehmigen“ da ist. */
    public static final String KEIN_LESERECHT =
            "Das dürfen nur Mitarbeiter, die Eingangsrechnungen sehen oder genehmigen dürfen.";

    private final AnmeldeCodes anmeldeCodes;
    private final FrontendUserProfileService frontendUserProfileService;

    /** Mitarbeiter hinter Token bzw. Anmeldung, sonst {@code null}. */
    public Mitarbeiter mitarbeiter(String token, Authentication authentication) {
        if (StringUtils.hasText(token)) {
            // Nur aktive Mitarbeiter: deaktivierte verlieren mit altem Token sofort den Zugriff.
            Mitarbeiter m = anmeldeCodes.findeAktiven(token).orElse(null);
            if (m != null) {
                return m;
            }
        }
        if (authentication != null && authentication.getPrincipal() instanceof FrontendUserPrincipal principal) {
            return frontendUserProfileService.findById(principal.getId())
                    .map(FrontendUserProfile::getMitarbeiter)
                    .orElse(null);
        }
        return null;
    }

    /**
     * Welche Eingangsrechnungen jemand sieht – wie die Liste der Offenen Posten: mit „genehmigen“ alle,
     * mit nur „sehen“ die genehmigten, ohne beides keine.
     */
    public record Sicht(boolean darfGenehmigen, boolean darfSehen) {
        public boolean zeigt(LieferantGeschaeftsdokument gd) {
            return darfGenehmigen || (darfSehen && Boolean.TRUE.equals(gd.getGenehmigt()));
        }
    }

    public Sicht sicht(String token, Authentication authentication) {
        Mitarbeiter m = mitarbeiter(token, authentication);
        return new Sicht(darfGenehmigen(m), darfSehen(m));
    }

    public boolean darfGenehmigen(String token, Authentication authentication) {
        return darfGenehmigen(mitarbeiter(token, authentication));
    }

    public static boolean darfGenehmigen(Mitarbeiter mitarbeiter) {
        return hat(mitarbeiter, Abteilung::getDarfRechnungenGenehmigen);
    }

    public static boolean darfSehen(Mitarbeiter mitarbeiter) {
        return hat(mitarbeiter, Abteilung::getDarfRechnungenSehen);
    }

    /** Wirft 403 mit {@link #KEIN_RECHT}, wenn das Recht „Rechnungen genehmigen“ fehlt. */
    public void pruefeGenehmigen(String token, Authentication authentication) {
        if (!darfGenehmigen(token, authentication)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_RECHT);
        }
    }

    /**
     * Die Sicht des Aufrufers, wenn er Eingangsrechnungen sehen oder genehmigen darf; sonst 403 mit
     * {@link #KEIN_LESERECHT}. Der Aufrufer filtert geladene Rechnungen mit {@link Sicht#zeigt}.
     */
    public Sicht pruefeSehenOderGenehmigen(String token, Authentication authentication) {
        Sicht sicht = sicht(token, authentication);
        if (!sicht.darfGenehmigen() && !sicht.darfSehen()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_LESERECHT);
        }
        return sicht;
    }

    private static boolean hat(Mitarbeiter mitarbeiter, Function<Abteilung, Boolean> haken) {
        if (mitarbeiter == null || mitarbeiter.getAbteilungen() == null) {
            return false;
        }
        return mitarbeiter.getAbteilungen().stream().anyMatch(abt -> Boolean.TRUE.equals(haken.apply(abt)));
    }
}
