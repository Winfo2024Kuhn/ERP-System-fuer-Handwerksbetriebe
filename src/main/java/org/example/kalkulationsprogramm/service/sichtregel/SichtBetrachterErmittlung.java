package org.example.kalkulationsprogramm.service.sichtregel;

import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Baut den {@link SichtBetrachter} aus der geprüften Anmeldung – gleich für PC und Handy-App.
 *
 * <ul>
 *   <li>PC ({@link FrontendUserPrincipal}): Admin sieht alles; sonst zählt der verknüpfte Mitarbeiter.</li>
 *   <li>Handy ({@link MobilePrincipal}): der angemeldete Mitarbeiter.</li>
 *   <li>Mitarbeiter: nur aktive Menschen; Geschäftsführung sieht alles, sonst gelten seine Abteilungen.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SichtBetrachterErmittlung {

    private final FrontendUserProfileRepository profileRepository;
    private final MitarbeiterRepository mitarbeiterRepository;

    public SichtBetrachter aus(Authentication authentication) {
        if (authentication == null) {
            return SichtBetrachter.NIEMAND;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof MobilePrincipal handy) {
            return handy.mitarbeiterId() == null ? SichtBetrachter.NIEMAND
                    : mitarbeiterRepository.findById(handy.mitarbeiterId())
                            .map(m -> ausMitarbeiter(m, false))
                            .orElse(SichtBetrachter.NIEMAND);
        }
        if (principal instanceof FrontendUserPrincipal pc && pc.isEnabled()) {
            boolean admin = pc.hasRole(FrontendUserRole.ADMIN);
            Optional<Mitarbeiter> eigener = pc.getId() == null ? Optional.empty()
                    : profileRepository.findById(pc.getId())
                            .filter(FrontendUserProfile::isActive)
                            .map(FrontendUserProfile::getMitarbeiter);
            return eigener.map(m -> ausMitarbeiter(m, admin))
                    .orElse(admin ? new SichtBetrachter(true, null, null) : SichtBetrachter.NIEMAND);
        }
        return SichtBetrachter.NIEMAND;
    }

    private static SichtBetrachter ausMitarbeiter(Mitarbeiter m, boolean admin) {
        if (!istAktiverMensch(m)) {
            return admin ? new SichtBetrachter(true, null, null) : SichtBetrachter.NIEMAND;
        }
        boolean siehtAlles = admin || Boolean.TRUE.equals(m.getIstGeschaeftsfuehrer());
        return new SichtBetrachter(siehtAlles, m.getId(), m.getAbteilungen().stream()
                .map(Abteilung::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
    }

    private static boolean istAktiverMensch(Mitarbeiter m) {
        return m != null && m.getId() != null && m.getArt() == MitarbeiterArt.MENSCH
                && Boolean.TRUE.equals(m.getAktiv());
    }
}
