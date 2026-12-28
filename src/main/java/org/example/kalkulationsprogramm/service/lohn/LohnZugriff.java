package org.example.kalkulationsprogramm.service.lohn;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Wer Lohndaten sehen darf: Admins, die Geschäftsführung und Abteilungen mit dem Recht
 * „Löhne &amp; Lohnabrechnungen sehen“ – nur am PC, nie über die Handy-App.
 *
 * <p>Geschäftsführung heißt: Der angemeldete Benutzer ist (Benutzer verwalten → Mitarbeiter)
 * einem aktiven Mitarbeiter mit Haken „Geschäftsführer“ zugeordnet. Abteilungsrecht heißt: Der
 * zugeordnete Mitarbeiter ist aktiv, ein Mensch (kein System-Mitarbeiter) und in mindestens einer
 * Abteilung mit {@code darfLohnSehen}. Die eine Lohnregel des Programms: Lohnabrechnungen
 * ({@code /api/lohnabrechnungen/**}) und Stundenlohn-Verlauf (beides über {@code LohnZugriffRegel}),
 * Lohnfelder der Mitarbeiter-Stammdaten ({@code MitarbeiterController}), Lohnkosten der Erfolgsanalyse und
 * {@code GET /api/lohnabrechnungen/berechtigung}. Sie erlaubt nur das Ansehen: Ändern dürfen Löhne und
 * Lohnabrechnungen nur Admins ({@code NurAdminAmPc}). Ebenso nur für Admins sind die Lohn-Stammdaten der Firma
 * (schreibende {@code /api/lohn-stammdaten/**}) und die BG-Bescheide ({@code /api/firma/**}).</p>
 *
 * <p>Läuft auch in der Security-Filterkette (ohne offene Session der Datenbank), deshalb eine
 * eigene lesende Transaktion für den Zugriff auf den Mitarbeiter am Profil.</p>
 */
@Service
@RequiredArgsConstructor
public class LohnZugriff {

    private static final String ADMIN = "ROLE_" + FrontendUserRole.ADMIN.name();

    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;

    @Transactional(readOnly = true)
    public boolean darfLohnSehen(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || authentication.getPrincipal() instanceof MobilePrincipal) {
            return false;
        }
        if (istAdmin(authentication)) {
            return true;
        }
        if (!(authentication.getPrincipal() instanceof FrontendUserPrincipal)) {
            return false;
        }
        return angemeldeterMitarbeiter.handelnderMitarbeiter(authentication)
                .filter(m -> istAktiverGeschaeftsfuehrer(m) || hatAbteilungsRecht(m))
                .isPresent();
    }

    /** Rolle Admin wie in der übrigen Rechteprüfung ({@code ROLE_ADMIN} an der Anmeldung). */
    private static boolean istAdmin(Authentication authentication) {
        return authentication.getAuthorities() != null && authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(ADMIN::equals);
    }

    private static boolean istAktiverGeschaeftsfuehrer(Mitarbeiter m) {
        return Boolean.TRUE.equals(m.getIstGeschaeftsfuehrer()) && Boolean.TRUE.equals(m.getAktiv());
    }

    /** Aktiver Mensch in mindestens einer Abteilung mit „Löhne sehen“. */
    private static boolean hatAbteilungsRecht(Mitarbeiter m) {
        return Boolean.TRUE.equals(m.getAktiv()) && m.getArt() == MitarbeiterArt.MENSCH && m.getAbteilungen() != null
                && m.getAbteilungen().stream().anyMatch(a -> Boolean.TRUE.equals(a.getDarfLohnSehen()));
    }
}
