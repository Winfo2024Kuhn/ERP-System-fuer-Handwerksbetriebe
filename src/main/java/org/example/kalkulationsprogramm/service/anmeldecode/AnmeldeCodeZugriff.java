package org.example.kalkulationsprogramm.service.anmeldecode;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Wer darf den Anmelde-Code eines Mitarbeiters sehen oder neu erzeugen? Mit dem Code meldet man sich in der
 * Handy-App als dieser Mitarbeiter an – auch von außerhalb. Deshalb nur Admins und der Mitarbeiter selbst
 * (aktiver Mensch, der mit dem angemeldeten Büro-Benutzer verknüpft ist). Eine Handy-Anmeldung nie – auch
 * nicht für den eigenen Code: Wer nur den Code hat, darf ihn weder auslesen noch austauschen. Das gilt hier
 * unabhängig davon, dass die Filterkette diese Adressen für Handys ohnehin nicht öffnet.
 */
@Component
@RequiredArgsConstructor
public class AnmeldeCodeZugriff {

    private final AngemeldeterMitarbeiterService angemeldeter;

    public boolean darfSehen(Authentication anmeldung, Long mitarbeiterId) {
        if (anmeldung == null || anmeldung.getPrincipal() instanceof MobilePrincipal) {
            return false;
        }
        if (anmeldung.getPrincipal() instanceof FrontendUserPrincipal benutzer && benutzer.hasRole(FrontendUserRole.ADMIN)) {
            return true;
        }
        return angemeldeter.handelnderMitarbeiter(anmeldung)
                .filter(m -> m.getArt() == MitarbeiterArt.MENSCH && Boolean.TRUE.equals(m.getAktiv()))
                .map(m -> m.getId() != null && m.getId().equals(mitarbeiterId))
                .orElse(false);
    }
}
