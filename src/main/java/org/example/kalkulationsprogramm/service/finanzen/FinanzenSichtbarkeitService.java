package org.example.kalkulationsprogramm.service.finanzen;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Recht „Finanzen & Controlling sehen“: Wer bekommt am PC den Reiter mit Offenen Posten,
 * Rechnungen, Belegen & Kasse, Mietabrechnung, Erfolgsanalyse, Kostenstellen und festen Kosten?
 *
 * <ul>
 * <li>Administratoren immer,</li>
 * <li>die Geschäftsführung (verknüpfter, aktiver Mitarbeiter mit Haken „Geschäftsführer“) immer,</li>
 * <li>sonst, wenn der verknüpfte, aktive Mitarbeiter in mindestens einer Abteilung mit
 * {@link Abteilung#getDarfFinanzenSehen()} ist.</li>
 * </ul>
 * Handy-App, nicht angemeldete und deaktivierte Zugänge: nie. Das Backend sperrt die Finanzen-Daten
 * ohne dieses Recht ({@code config.FinanzenZugriffInterceptor}). Lohnbeträge bleiben zusätzlich hinter
 * {@code LohnZugriff} – das Finanzen-Recht allein zeigt keine Löhne.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FinanzenSichtbarkeitService {

    private final FrontendUserProfileRepository profileRepository;

    public boolean darfFinanzenSehen(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof FrontendUserPrincipal principal)
                || !principal.isEnabled()) {
            return false;
        }
        if (principal.hasRole(FrontendUserRole.ADMIN)) {
            return true;
        }
        if (principal.getId() == null) {
            return false;
        }
        return profileRepository.findById(principal.getId())
                .filter(FrontendUserProfile::isActive)
                .map(FrontendUserProfile::getMitarbeiter)
                .filter(FinanzenSichtbarkeitService::istAktiverMensch)
                .map(m -> Boolean.TRUE.equals(m.getIstGeschaeftsfuehrer())
                        || m.getAbteilungen().stream().anyMatch(a -> Boolean.TRUE.equals(a.getDarfFinanzenSehen())))
                .orElse(false);
    }

    private static boolean istAktiverMensch(Mitarbeiter m) {
        return m.getId() != null && m.getArt() == MitarbeiterArt.MENSCH && Boolean.TRUE.equals(m.getAktiv());
    }
}
