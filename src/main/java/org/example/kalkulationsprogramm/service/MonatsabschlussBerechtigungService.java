package org.example.kalkulationsprogramm.service;

import java.util.Optional;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Wer Monate abschließen, wieder öffnen und für DATEV ausgeben darf: jeder Admin, dessen Benutzer mit
 * einem aktiven Mitarbeiter verknüpft ist. Der Mitarbeiter steht mit Namen im Verlauf, deshalb reicht
 * die Admin-Rolle allein nicht. Einen Abteilungs-Haken dafür gibt es seit V482 nicht mehr.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MonatsabschlussBerechtigungService {

    public static final String NUR_ADMIN = "Den Monatsabschluss sehen und bearbeiten nur Admins.";
    public static final String OHNE_MITARBEITER = "Dein Benutzer hat keinen aktiven Mitarbeiter. Bitte zuerst unter "
            + "„Benutzer verwalten“ einen Mitarbeiter verknüpfen, denn sein Name steht im Verlauf des Monatsabschlusses.";

    private final FrontendUserProfileRepository profileRepository;

    public boolean darfMonatAbschliessen(Authentication authentication) {
        return istAdmin(authentication) && akteur(authentication).isPresent();
    }

    /** Der Mitarbeiter hinter der Anmeldung; ohne Recht 403 mit einer Meldung, die sagt, woran es liegt. */
    public Mitarbeiter verlangeAkteur(Authentication authentication) {
        if (!istAdmin(authentication)) {
            throw new AccessDeniedException(NUR_ADMIN);
        }
        return akteur(authentication).orElseThrow(() -> new AccessDeniedException(OHNE_MITARBEITER));
    }

    private static boolean istAdmin(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof FrontendUserPrincipal principal
                && principal.isEnabled() && principal.hasRole(FrontendUserRole.ADMIN);
    }

    private Optional<Mitarbeiter> akteur(Authentication authentication) {
        Long profilId = ((FrontendUserPrincipal) authentication.getPrincipal()).getId();
        if (profilId == null) {
            return Optional.empty();
        }
        return profileRepository.findById(profilId)
                .filter(FrontendUserProfile::isActive)
                .map(FrontendUserProfile::getMitarbeiter)
                .filter(m -> m.getId() != null && m.getArt() == MitarbeiterArt.MENSCH
                        && Boolean.TRUE.equals(m.getAktiv()));
    }
}
