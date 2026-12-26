package org.example.kalkulationsprogramm.service;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Das Benutzerprofil zur Anmeldung – für alles, was jeder nur für sich selbst darf („Meine Abwesenheit“, „Meine Anträge“).
 * Wer gemeint ist, kommt nie aus Pfad, Query oder Body.
 */
@Component
@RequiredArgsConstructor
public class AngemeldetesProfil {

    private final EmailSignatureService anmeldung;
    private final FrontendUserProfileRepository profile;

    /** @throws ResponseStatusException 404, wenn zur Anmeldung kein Benutzerprofil gehört */
    public Long id(Authentication authentication) {
        return anmeldung.angemeldeteProfilId(authentication).orElseThrow(AngemeldetesProfil::ohneProfil);
    }

    /** @throws ResponseStatusException 404, wenn zur Anmeldung kein Benutzerprofil gehört */
    public FrontendUserProfile laden(Authentication authentication) {
        return finde(authentication).orElseThrow(AngemeldetesProfil::ohneProfil);
    }

    public Optional<FrontendUserProfile> finde(Authentication authentication) {
        return anmeldung.angemeldeteProfilId(authentication).flatMap(profile::findById);
    }

    private static ResponseStatusException ohneProfil() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Zu deiner Anmeldung gibt es kein Benutzerprofil.");
    }
}
