package org.example.kalkulationsprogramm.service.sichtregel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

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
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

/** Wer schaut? PC-Anmeldung oder Handy-Code, jeweils mit Admin/GF und Abteilungen. Dummy: Max Mustermann. */
@ExtendWith(MockitoExtension.class)
class SichtBetrachterErmittlungTest {

    @Mock
    private FrontendUserProfileRepository profileRepository;
    @Mock
    private MitarbeiterRepository mitarbeiterRepository;

    @InjectMocks
    private SichtBetrachterErmittlung ermittlung;

    private static Mitarbeiter max(boolean gf, Long... abteilungIds) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(7L);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setIstGeschaeftsfuehrer(gf);
        for (Long id : abteilungIds) {
            Abteilung a = new Abteilung();
            a.setId(id);
            m.getAbteilungen().add(a);
        }
        return m;
    }

    private static Authentication pc(FrontendUserRole rolle) {
        FrontendUserPrincipal p = new FrontendUserPrincipal(5L, "max", "Max Mustermann", "x", true, Set.of(rolle));
        return new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities());
    }

    private static Authentication handy(long mitarbeiterId) {
        return new UsernamePasswordAuthenticationToken(new MobilePrincipal(mitarbeiterId), null, Set.of());
    }

    private void profilMit(Mitarbeiter m) {
        FrontendUserProfile profil = new FrontendUserProfile();
        profil.setMitarbeiter(m);
        when(profileRepository.findById(5L)).thenReturn(Optional.of(profil));
    }

    @Test
    void ohneAnmeldung_niemand() {
        assertThat(ermittlung.aus(null)).isEqualTo(SichtBetrachter.NIEMAND);
    }

    @Test
    void admin_siehtAlles() {
        profilMit(max(false));
        SichtBetrachter b = ermittlung.aus(pc(FrontendUserRole.ADMIN));
        assertThat(b.siehtAlles()).isTrue();
        assertThat(b.mitarbeiterId()).isEqualTo(7L);
    }

    @Test
    void pcBenutzer_mitAbteilungen() {
        profilMit(max(false, 10L, 20L));
        SichtBetrachter b = ermittlung.aus(pc(FrontendUserRole.USER));
        assertThat(b).isEqualTo(new SichtBetrachter(false, 7L, Set.of(10L, 20L)));
    }

    @Test
    void pcBenutzer_geschaeftsfuehrer_siehtAlles() {
        profilMit(max(true));
        assertThat(ermittlung.aus(pc(FrontendUserRole.USER)).siehtAlles()).isTrue();
    }

    @Test
    void pcBenutzer_inaktiverMitarbeiter_zaehltNicht() {
        Mitarbeiter m = max(true, 10L);
        m.setAktiv(false);
        profilMit(m);
        assertThat(ermittlung.aus(pc(FrontendUserRole.USER))).isEqualTo(SichtBetrachter.NIEMAND);
    }

    @Test
    void pcBenutzer_ohneMitarbeiter_niemand() {
        when(profileRepository.findById(5L)).thenReturn(Optional.of(new FrontendUserProfile()));
        assertThat(ermittlung.aus(pc(FrontendUserRole.USER))).isEqualTo(SichtBetrachter.NIEMAND);
    }

    @Test
    void handy_mitAbteilungenWieAmPc() {
        when(mitarbeiterRepository.findById(7L)).thenReturn(Optional.of(max(false, 10L)));
        assertThat(ermittlung.aus(handy(7L))).isEqualTo(new SichtBetrachter(false, 7L, Set.of(10L)));
    }

    @Test
    void handy_geschaeftsfuehrer_siehtAlles() {
        when(mitarbeiterRepository.findById(7L)).thenReturn(Optional.of(max(true)));
        assertThat(ermittlung.aus(handy(7L)).siehtAlles()).isTrue();
    }

    @Test
    void handy_keinMensch_niemand() {
        Mitarbeiter system = max(true);
        system.setArt(MitarbeiterArt.SYSTEM);
        when(mitarbeiterRepository.findById(7L)).thenReturn(Optional.of(system));
        assertThat(ermittlung.aus(handy(7L))).isEqualTo(SichtBetrachter.NIEMAND);
    }
}
