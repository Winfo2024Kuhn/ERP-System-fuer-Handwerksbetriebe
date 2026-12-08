package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.AbteilungDokumentBerechtigungRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.service.beleg.BelegTestDaten.abteilung;
import static org.example.kalkulationsprogramm.service.beleg.BelegTestDaten.mitarbeiter;
import static org.example.kalkulationsprogramm.service.beleg.BelegTestDaten.mobileAuth;
import static org.example.kalkulationsprogramm.service.beleg.BelegTestDaten.pcAuth;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Wer ruft auf, und darf er Belege sehen oder erfassen? Fehlt ein Recht, kommt 403 mit Meldung. */
@ExtendWith(MockitoExtension.class)
class BelegZugriffTest {

    @Mock private AnmeldeCodes anmeldeCodes;
    @Mock private MitarbeiterRepository mitarbeiterRepository;
    @Mock private FrontendUserProfileRepository frontendUserProfileRepository;
    @Mock private AbteilungDokumentBerechtigungRepository berechtigungRepository;

    @InjectMocks private BelegZugriff zugriff;

    @Nested
    @DisplayName("Rechte aus den Abteilungen")
    class Rechte {

        @Test
        @DisplayName("ohne Abteilung keine Rechte")
        void ohneAbteilung() {
            BelegDto.PermissionResponse r = zugriff.rechte(mitarbeiter(7L, Set.of()));

            assertThat(r.isDarfSehen()).isFalse();
            assertThat(r.isDarfScannen()).isFalse();
        }

        @Test
        @DisplayName("Abteilung mit BELEG-Recht sieht und scannt")
        void mitBelegRecht() {
            Mitarbeiter m = mitarbeiter(7L, Set.of(abteilung(11L)));
            given(berechtigungRepository.findSichtbareTypenByAbteilungIds(List.of(11L)))
                    .willReturn(List.of("BELEG", "RECHNUNG"));
            given(berechtigungRepository.findScanbarTypenByAbteilungIds(List.of(11L)))
                    .willReturn(List.of("BELEG"));

            BelegDto.PermissionResponse r = zugriff.rechte(m);

            assertThat(r.isDarfSehen()).isTrue();
            assertThat(r.isDarfScannen()).isTrue();
        }

        @Test
        @DisplayName("Rechte nur für andere Dokumenttypen zählen nicht")
        void belegNichtInListe() {
            Mitarbeiter m = mitarbeiter(7L, Set.of(abteilung(11L)));
            given(berechtigungRepository.findSichtbareTypenByAbteilungIds(List.of(11L)))
                    .willReturn(List.of("RECHNUNG", "LIEFERSCHEIN"));
            given(berechtigungRepository.findScanbarTypenByAbteilungIds(List.of(11L)))
                    .willReturn(List.of());

            BelegDto.PermissionResponse r = zugriff.rechte(m);

            assertThat(r.isDarfSehen()).isFalse();
            assertThat(r.isDarfScannen()).isFalse();
        }

        @Test
        @DisplayName("darfScannen nur mit BELEG in der Scan-Liste; ohne Aufrufer nie (kein NPE)")
        void darfScannen() {
            Mitarbeiter m = mitarbeiter(7L, Set.of(abteilung(11L)));
            given(berechtigungRepository.findSichtbareTypenByAbteilungIds(anyList())).willReturn(List.of("BELEG"));
            given(berechtigungRepository.findScanbarTypenByAbteilungIds(anyList())).willReturn(List.of("BELEG"));

            assertThat(zugriff.darfScannen(m)).isTrue();
            assertThat(zugriff.darfScannen(null)).isFalse();
            assertThat(zugriff.darfSehen(null)).isFalse();
        }
    }

    // Regression: Früher wurde der PC-Login über den Benutzernamen auf die E-Mail des Mitarbeiters abgebildet.
    // Heute zählt nur die feste Verknüpfung FrontendUserProfile.mitarbeiter.
    @Nested
    @DisplayName("Aufrufer aus Anmelde-Code, Handy-Anmeldung oder PC-Sitzung")
    class Aufrufer {

        @Test
        @DisplayName("Handy-Anmeldung: nur aktiver Mitarbeiter")
        void handy() {
            Mitarbeiter aktiv = mitarbeiter(42L, Set.of());
            aktiv.setAktiv(true);
            Mitarbeiter inaktiv = mitarbeiter(43L, Set.of());
            inaktiv.setAktiv(false);
            given(mitarbeiterRepository.findById(42L)).willReturn(Optional.of(aktiv));
            given(mitarbeiterRepository.findById(43L)).willReturn(Optional.of(inaktiv));
            given(mitarbeiterRepository.findById(44L)).willReturn(Optional.empty());

            assertThat(zugriff.aufrufer(null, mobileAuth(42L))).isEqualTo(aktiv);
            assertThat(zugriff.aufrufer(null, mobileAuth(43L))).isNull();
            assertThat(zugriff.aufrufer(null, mobileAuth(44L))).isNull();
        }

        @Test
        @DisplayName("PC: verknüpfter Mitarbeiter, auch wenn Benutzername und E-Mail nichts gemeinsam haben")
        void pcMitVerknuepfung() {
            Mitarbeiter m = aktiverMensch(42L);
            m.setEmail("max@firma.example");
            given(frontendUserProfileRepository.findById(7L)).willReturn(Optional.of(profil(m)));

            assertThat(zugriff.aufrufer(null, pcAuth(7L, "anderer-username"))).isEqualTo(m);
        }

        @Test
        @DisplayName("PC ohne Verknüpfung: kein Mitarbeiter, auch nicht über gleichlautenden Benutzernamen")
        void pcOhneVerknuepfung() {
            given(frontendUserProfileRepository.findById(7L)).willReturn(Optional.of(profil(null)));

            assertThat(zugriff.aufrufer(null, pcAuth(7L, "Buchhalter@Firma.Example"))).isNull();
            verify(mitarbeiterRepository, never()).findAktiveMenschen();
        }

        @Test
        @DisplayName("PC: unbekanntes Profil, deaktivierter Mitarbeiter und System-Profil zählen nicht")
        void pcNichtZugeordnet() {
            given(frontendUserProfileRepository.findById(9L)).willReturn(Optional.empty());
            Mitarbeiter inaktiv = aktiverMensch(42L);
            inaktiv.setAktiv(false);
            given(frontendUserProfileRepository.findById(7L)).willReturn(Optional.of(profil(inaktiv)));
            Mitarbeiter system = aktiverMensch(43L);
            system.setArt(MitarbeiterArt.SYSTEM);
            given(frontendUserProfileRepository.findById(8L)).willReturn(Optional.of(profil(system)));

            assertThat(zugriff.aufrufer(null, pcAuth(9L, "irgendwer@firma.example"))).isNull();
            assertThat(zugriff.aufrufer(null, pcAuth(7L, "x@y.example"))).isNull();
            assertThat(zugriff.aufrufer(null, pcAuth(8L, "test@example.com"))).isNull();
        }

        @Test
        @DisplayName("Anmelde-Code hat Vorrang vor der Sitzung; ohne beides niemand")
        void codeVorSitzung() {
            Mitarbeiter perCode = mitarbeiter(100L, Set.of());
            given(anmeldeCodes.findeAktiven("abc-token")).willReturn(Optional.of(perCode));

            assertThat(zugriff.aufrufer("abc-token", pcAuth(7L, "egal"))).isEqualTo(perCode);
            assertThat(zugriff.aufrufer(null, null)).isNull();
            assertThat(zugriff.aufrufer("", null)).isNull();
        }
    }

    @Nested
    @DisplayName("403 mit Meldung, wenn ein Recht fehlt")
    class MitRecht {

        @Test
        @DisplayName("mitLeserecht: Aufrufer zurück oder 403 „Für Belege fehlt die Berechtigung.“")
        void leserecht() {
            Mitarbeiter max = berechtigt("BELEG", null);

            assertThat(zugriff.mitLeserecht("code-max", null)).isSameAs(max);
            assertThatThrownBy(() -> zugriff.mitLeserecht(null, null))
                    .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                        assertThat(e.getReason()).isEqualTo(BelegZugriff.KEIN_RECHT);
                    });
        }

        @Test
        @DisplayName("mitSchreibrecht: Lesen allein reicht nicht → 403 mit eigener Meldung")
        void schreibrecht() {
            berechtigt("BELEG", null);

            assertThatThrownBy(() -> zugriff.mitSchreibrecht("code-max", null))
                    .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                        assertThat(e.getReason()).isEqualTo(BelegZugriff.KEIN_SCHREIBRECHT);
                    });
        }

        @Test
        @DisplayName("mitSchreibrecht: mit Scan-Recht kommt der Aufrufer zurück")
        void schreibrechtVorhanden() {
            Mitarbeiter max = berechtigt("BELEG", "BELEG");

            assertThat(zugriff.mitSchreibrecht("code-max", null)).isSameAs(max);
        }

        private Mitarbeiter berechtigt(String sichtbar, String scanbar) {
            Mitarbeiter max = mitarbeiter(7L, Set.of(abteilung(11L)));
            given(anmeldeCodes.findeAktiven("code-max")).willReturn(Optional.of(max));
            given(berechtigungRepository.findSichtbareTypenByAbteilungIds(List.of(11L)))
                    .willReturn(List.of(sichtbar));
            given(berechtigungRepository.findScanbarTypenByAbteilungIds(List.of(11L)))
                    .willReturn(scanbar == null ? List.of() : List.of(scanbar));
            return max;
        }
    }

    private static Mitarbeiter aktiverMensch(Long id) {
        Mitarbeiter m = mitarbeiter(id, Set.<Abteilung>of());
        m.setAktiv(true);
        m.setArt(MitarbeiterArt.MENSCH);
        return m;
    }

    private static FrontendUserProfile profil(Mitarbeiter m) {
        FrontendUserProfile profile = new FrontendUserProfile();
        profile.setId(7L);
        profile.setMitarbeiter(m);
        return profile;
    }
}
