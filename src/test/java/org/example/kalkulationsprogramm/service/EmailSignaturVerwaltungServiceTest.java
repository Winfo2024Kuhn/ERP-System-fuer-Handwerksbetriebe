package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.dto.Email.EmailSignaturDto;
import org.example.kalkulationsprogramm.repository.EmailSignatureRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.EmailSignaturVerwaltungService.Benutzer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmailSignaturVerwaltungServiceTest {

    @Mock private EmailSignatureRepository signaturRepository;
    @Mock private FrontendUserProfileRepository profilRepository;
    @Mock private EmailSignatureService signaturService;

    private EmailSignaturVerwaltungService service;

    private final FrontendUserProfile max = profil(5L, "Max Mustermann");
    private final FrontendUserProfile erika = profil(6L, "Erika Musterfrau");
    private final FrontendUserProfile chef = profil(1L, "Chef Mustermann");

    private static final Benutzer MAX = new Benutzer(5L, false);
    private static final Benutzer CHEF = new Benutzer(1L, true);

    private static FrontendUserProfile profil(Long id, String name) {
        FrontendUserProfile p = new FrontendUserProfile();
        p.setId(id);
        p.setDisplayName(name);
        return p;
    }

    private static EmailSignature signatur(Long id, FrontendUserProfile besitzer) {
        EmailSignature s = new EmailSignature();
        s.setId(id);
        s.setName("Signatur " + id);
        s.setHtml("<p>Gruß</p>");
        s.setBesitzer(besitzer);
        return s;
    }

    @BeforeEach
    void setup() {
        service = new EmailSignaturVerwaltungService(signaturRepository, profilRepository, signaturService);
        when(profilRepository.findById(5L)).thenReturn(Optional.of(max));
        when(profilRepository.findById(6L)).thenReturn(Optional.of(erika));
        when(profilRepository.findById(1L)).thenReturn(Optional.of(chef));
    }

    @Nested
    @DisplayName("Benutzer aus der Anmeldung")
    class BenutzerErmitteln {

        @Test
        void profilUndAdminRolleAusDerAnmeldung() {
            var auth = new UsernamePasswordAuthenticationToken("chef", null, AuthorityUtils.createAuthorityList("ROLE_ADMIN"));
            when(signaturService.angemeldeteProfilId(auth)).thenReturn(Optional.of(1L));
            assertThat(service.benutzer(auth)).isEqualTo(new Benutzer(1L, true));
        }

        @Test
        void ohneAnmeldungKeiner() {
            when(signaturService.angemeldeteProfilId(null)).thenReturn(Optional.empty());
            assertThat(service.benutzer(null)).isEqualTo(Benutzer.KEINER);
        }
    }

    @Nested
    @DisplayName("Sichtbarkeit")
    class Sichtbarkeit {

        @Test
        void benutzerSiehtEigeneUndSeineStandardSignatur() {
            max.setDefaultSignature(signatur(3L, null));
            when(signaturRepository.findById(1L)).thenReturn(Optional.of(signatur(1L, max)));
            when(signaturRepository.findById(2L)).thenReturn(Optional.of(signatur(2L, erika)));
            when(signaturRepository.findById(3L)).thenReturn(Optional.of(signatur(3L, null)));

            assertThat(service.sichtbare(1L, MAX)).isPresent();
            assertThat(service.sichtbare(2L, MAX)).isEmpty();
            assertThat(service.sichtbare(3L, MAX)).isPresent();
            assertThat(service.sichtbare(3L, Benutzer.KEINER)).isEmpty();
            assertThat(service.sichtbare(null, CHEF)).isEmpty();
            assertThat(service.sichtbare(2L, CHEF)).isPresent();
        }
    }

    @Nested
    @DisplayName("Vorbelegung beim Schreiben")
    class Vorbelegung {

        @Test
        void standardSignaturBenutzerBekommtImmerDieEigene() {
            EmailSignature eigene = signatur(1L, max);
            when(signaturService.getDefaultForFrontendUser(5L, null)).thenReturn(Optional.of(eigene));

            Optional<EmailSignaturDto> dto = service.standardSignatur(MAX, 6L, "Erika Musterfrau");

            assertThat(dto).map(EmailSignaturDto::id).contains(1L);
            verify(signaturService, never()).getDefaultForFrontendUser(6L, "Erika Musterfrau");
        }

        @Test
        void standardSignaturAdminDarfNachAnderenFragen() {
            when(signaturService.getDefaultForFrontendUser(6L, null)).thenReturn(Optional.of(signatur(2L, erika)));

            assertThat(service.standardSignatur(CHEF, 6L, null)).map(EmailSignaturDto::id).contains(2L);
            assertThat(service.standardSignatur(Benutzer.KEINER, null, null)).isEmpty();
        }
    }
}
