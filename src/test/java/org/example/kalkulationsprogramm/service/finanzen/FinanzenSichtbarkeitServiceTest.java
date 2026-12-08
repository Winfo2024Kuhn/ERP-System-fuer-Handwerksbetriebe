package org.example.kalkulationsprogramm.service.finanzen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;

/** Wer sieht den Reiter „Finanzen & Controlling“? Dummy-Daten: Max Mustermann. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FinanzenSichtbarkeitServiceTest {

    @Mock FrontendUserProfileRepository profiles;
    @InjectMocks FinanzenSichtbarkeitService service;

    private Mitarbeiter mitarbeiter(boolean abteilungsRecht, boolean gf) {
        Abteilung ohne = new Abteilung();
        ohne.setDarfFinanzenSehen(false);
        Abteilung mit = new Abteilung();
        mit.setDarfFinanzenSehen(abteilungsRecht);
        Mitarbeiter m = new Mitarbeiter();
        m.setId(9L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setAktiv(true);
        m.setArt(MitarbeiterArt.MENSCH);
        m.setIstGeschaeftsfuehrer(gf);
        m.setAbteilungen(Set.of(ohne, mit));
        return m;
    }

    private void profil(Mitarbeiter m, boolean aktiv) {
        FrontendUserProfile p = new FrontendUserProfile();
        p.setId(70L);
        p.setActive(aktiv);
        p.setMitarbeiter(m);
        when(profiles.findById(70L)).thenReturn(Optional.of(p));
    }

    private static UsernamePasswordAuthenticationToken pc(FrontendUserRole... rollen) {
        var principal = new FrontendUserPrincipal(70L, "max@example.com", "Max Mustermann", "", true, Set.of(rollen));
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    @Test
    @DisplayName("Admin sieht Finanzen immer, ohne Profil nachzuschlagen")
    void admin() {
        assertThat(service.darfFinanzenSehen(pc(FrontendUserRole.ADMIN))).isTrue();
        verifyNoInteractions(profiles);
    }

    @Test
    @DisplayName("Recht über eine von mehreren Abteilungen reicht")
    void abteilungsRecht() {
        profil(mitarbeiter(true, false), true);
        assertThat(service.darfFinanzenSehen(pc(FrontendUserRole.USER))).isTrue();
    }

    @Test
    @DisplayName("Aktive Geschäftsführung sieht Finanzen auch ohne Abteilungsrecht")
    void geschaeftsfuehrung() {
        profil(mitarbeiter(false, true), true);
        assertThat(service.darfFinanzenSehen(pc(FrontendUserRole.USER))).isTrue();
    }

    @Test
    @DisplayName("Andere Rechte der Abteilung (Rechnungen sehen, Zeiterfassung) reichen nicht")
    void andereRechteReichenNicht() {
        Mitarbeiter m = mitarbeiter(false, false);
        m.getAbteilungen().forEach(a -> {
            a.setDarfRechnungenSehen(true);
            a.setDarfZeiterfassungSehen(true);
        });
        profil(m, true);
        assertThat(service.darfFinanzenSehen(pc(FrontendUserRole.USER))).isFalse();
    }

    @Test
    @DisplayName("Kein Recht: Profil inaktiv, Mitarbeiter inaktiv oder System, ohne Mitarbeiter, ohne Profil")
    void ohneRecht() {
        profil(mitarbeiter(true, false), false);
        assertThat(service.darfFinanzenSehen(pc(FrontendUserRole.USER))).isFalse();

        Mitarbeiter inaktiv = mitarbeiter(true, true);
        inaktiv.setAktiv(false);
        profil(inaktiv, true);
        assertThat(service.darfFinanzenSehen(pc(FrontendUserRole.USER))).isFalse();

        Mitarbeiter system = mitarbeiter(true, false);
        system.setArt(MitarbeiterArt.SYSTEM);
        profil(system, true);
        assertThat(service.darfFinanzenSehen(pc(FrontendUserRole.USER))).isFalse();

        profil(null, true);
        assertThat(service.darfFinanzenSehen(pc(FrontendUserRole.USER))).isFalse();

        when(profiles.findById(70L)).thenReturn(Optional.empty());
        assertThat(service.darfFinanzenSehen(pc(FrontendUserRole.USER))).isFalse();
    }

    @Test
    @DisplayName("Ohne Anmeldung, anonym, Handy-App, deaktivierter Zugang oder ohne Profil-ID: nein")
    void ohneGueltigenPcZugang() {
        assertThat(service.darfFinanzenSehen(null)).isFalse();
        assertThat(service.darfFinanzenSehen(new AnonymousAuthenticationToken("schluessel", "anonym",
                AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")))).isFalse();
        assertThat(service.darfFinanzenSehen(
                UsernamePasswordAuthenticationToken.authenticated(new MobilePrincipal(9L), null, List.of()))).isFalse();
        assertThat(service.darfFinanzenSehen(
                UsernamePasswordAuthenticationToken.unauthenticated(pc().getPrincipal(), null))).isFalse();

        var deaktiviert = new FrontendUserPrincipal(70L, "max@example.com", "Max Mustermann", "", false,
                Set.of(FrontendUserRole.ADMIN));
        assertThat(service.darfFinanzenSehen(
                UsernamePasswordAuthenticationToken.authenticated(deaktiviert, null, List.of()))).isFalse();

        var ohneId = new FrontendUserPrincipal(null, "max@example.com", "Max Mustermann", "", true, Set.of());
        assertThat(service.darfFinanzenSehen(
                UsernamePasswordAuthenticationToken.authenticated(ohneId, null, List.of()))).isFalse();
    }
}
