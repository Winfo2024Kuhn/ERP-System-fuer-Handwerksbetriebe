package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;

/** Lohndaten sehen Admins, die Geschäftsführung und Abteilungen mit „Löhne sehen“, sonst niemand. */
class LohnZugriffTest {

    private AngemeldeterMitarbeiterService angemeldeter;
    private LohnZugriff zugriff;

    @BeforeEach
    void setUp() {
        angemeldeter = mock(AngemeldeterMitarbeiterService.class);
        zugriff = new LohnZugriff(angemeldeter);
    }

    private static Authentication pc(FrontendUserRole rolle) {
        FrontendUserPrincipal p = new FrontendUserPrincipal(7L, "max", "Max Mustermann", "x", true, Set.of(rolle));
        return new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities());
    }

    private static Mitarbeiter max(Boolean gf, Boolean aktiv) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(3L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setIstGeschaeftsfuehrer(gf);
        m.setAktiv(aktiv);
        return m;
    }

    @Test
    void adminDarfOhneMitarbeiterNachzuschlagen() {
        assertThat(zugriff.darfLohnSehen(pc(FrontendUserRole.ADMIN))).isTrue();
        verify(angemeldeter, never()).handelnderMitarbeiter(any());
    }

    @Test
    void geschaeftsfuehrerDarf() {
        Authentication auth = pc(FrontendUserRole.USER);
        when(angemeldeter.handelnderMitarbeiter(auth)).thenReturn(Optional.of(max(true, true)));

        assertThat(zugriff.darfLohnSehen(auth)).isTrue();
    }

    @Test
    void normalerBenutzerDarfNicht() {
        Authentication auth = pc(FrontendUserRole.USER);
        when(angemeldeter.handelnderMitarbeiter(auth)).thenReturn(Optional.of(max(false, true)));

        assertThat(zugriff.darfLohnSehen(auth)).isFalse();
    }

    @Test
    void benutzerOhneMitarbeiterDarfNicht() {
        Authentication auth = pc(FrontendUserRole.USER);
        when(angemeldeter.handelnderMitarbeiter(auth)).thenReturn(Optional.empty());

        assertThat(zugriff.darfLohnSehen(auth)).isFalse();
    }

    @Test
    void ausgeschiedenerGeschaeftsfuehrerDarfNicht() {
        Authentication auth = pc(FrontendUserRole.USER);
        when(angemeldeter.handelnderMitarbeiter(auth)).thenReturn(Optional.of(max(true, false)));

        assertThat(zugriff.darfLohnSehen(auth)).isFalse();
    }

    private static Mitarbeiter inAbteilung(boolean lohnRecht) {
        Abteilung ohne = new Abteilung();
        ohne.setDarfLohnSehen(false);
        Abteilung buchhaltung = new Abteilung();
        buchhaltung.setDarfLohnSehen(lohnRecht);
        Mitarbeiter m = max(false, true);
        m.setAbteilungen(Set.of(ohne, buchhaltung));
        return m;
    }

    @Test
    void abteilungMitLohnRechtDarf() {
        Authentication auth = pc(FrontendUserRole.USER);
        when(angemeldeter.handelnderMitarbeiter(auth)).thenReturn(Optional.of(inAbteilung(true)));

        assertThat(zugriff.darfLohnSehen(auth)).isTrue();
    }

    @Test
    void abteilungOhneLohnRechtDarfNicht() {
        Authentication auth = pc(FrontendUserRole.USER);
        Mitarbeiter m = inAbteilung(false);
        m.getAbteilungen().forEach(a -> {
            a.setDarfFinanzenSehen(true);
            a.setDarfRechnungenSehen(true);
        });
        when(angemeldeter.handelnderMitarbeiter(auth)).thenReturn(Optional.of(m));

        assertThat(zugriff.darfLohnSehen(auth)).isFalse();
    }

    @Test
    void abteilungsRechtNurFuerAktiveMenschen() {
        Authentication auth = pc(FrontendUserRole.USER);
        Mitarbeiter ausgeschieden = inAbteilung(true);
        ausgeschieden.setAktiv(false);
        when(angemeldeter.handelnderMitarbeiter(auth)).thenReturn(Optional.of(ausgeschieden));
        assertThat(zugriff.darfLohnSehen(auth)).isFalse();

        Mitarbeiter system = inAbteilung(true);
        system.setArt(MitarbeiterArt.SYSTEM);
        when(angemeldeter.handelnderMitarbeiter(auth)).thenReturn(Optional.of(system));
        assertThat(zugriff.darfLohnSehen(auth)).isFalse();
    }

    @Test
    void ohneAnmeldungAnonymOderHandyAppDarfNicht() {
        assertThat(zugriff.darfLohnSehen(null)).isFalse();
        assertThat(zugriff.darfLohnSehen(new AnonymousAuthenticationToken("k", "anonym",
                AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")))).isFalse();
        MobilePrincipal mobil = new MobilePrincipal(3L);
        assertThat(zugriff.darfLohnSehen(new UsernamePasswordAuthenticationToken(mobil, null, Set.of()))).isFalse();
        verify(angemeldeter, never()).handelnderMitarbeiter(any());
    }
}
