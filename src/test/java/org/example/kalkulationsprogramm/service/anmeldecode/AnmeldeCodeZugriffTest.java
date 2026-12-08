package org.example.kalkulationsprogramm.service.anmeldecode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class AnmeldeCodeZugriffTest {

    @Mock
    AngemeldeterMitarbeiterService angemeldeter;
    @InjectMocks
    AnmeldeCodeZugriff zugriff;

    private static Authentication anmeldung(FrontendUserRole rolle) {
        var principal = new FrontendUserPrincipal(42L, "max.mustermann", "Max Mustermann", "hash", true, Set.of(rolle));
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    private static Mitarbeiter mensch(Long id) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setArt(MitarbeiterArt.MENSCH);
        m.setAktiv(true);
        return m;
    }

    @Test
    void adminSiehtJedenCode() {
        assertThat(zugriff.darfSehen(anmeldung(FrontendUserRole.ADMIN), 8L)).isTrue();
        verify(angemeldeter, never()).handelnderMitarbeiter(any());
    }

    @Test
    void mitarbeiterSiehtNurDenEigenenCode() {
        Authentication max = anmeldung(FrontendUserRole.USER);
        given(angemeldeter.handelnderMitarbeiter(max)).willReturn(Optional.of(mensch(7L)));

        assertThat(zugriff.darfSehen(max, 7L)).isTrue();
        assertThat(zugriff.darfSehen(max, 8L)).isFalse();
    }

    @Test
    void ohneVerknuepftenMitarbeiterOderAnmeldungNichts() {
        Authentication max = anmeldung(FrontendUserRole.USER);
        given(angemeldeter.handelnderMitarbeiter(max)).willReturn(Optional.empty());

        assertThat(zugriff.darfSehen(max, 7L)).isFalse();
        assertThat(zugriff.darfSehen(null, 7L)).isFalse();
    }

    @Test
    void ausgeschiedenerOderSystemMitarbeiterSiehtNichts() {
        Authentication max = anmeldung(FrontendUserRole.USER);
        Mitarbeiter ausgeschieden = mensch(7L);
        ausgeschieden.setAktiv(false);
        Mitarbeiter system = mensch(9L);
        system.setArt(MitarbeiterArt.SYSTEM);
        given(angemeldeter.handelnderMitarbeiter(max)).willReturn(Optional.of(ausgeschieden), Optional.of(system));

        assertThat(zugriff.darfSehen(max, 7L)).isFalse();
        assertThat(zugriff.darfSehen(max, 9L)).isFalse();
    }

    @Test
    void handyAnmeldungSiehtNieEinenCodeAuchNichtDenEigenen() {
        Authentication handy = new UsernamePasswordAuthenticationToken(new MobilePrincipal(7L), null, List.of());

        assertThat(zugriff.darfSehen(handy, 7L)).isFalse();
        verify(angemeldeter, never()).handelnderMitarbeiter(any());
    }
}
