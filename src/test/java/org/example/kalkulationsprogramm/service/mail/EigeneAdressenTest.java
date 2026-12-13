package org.example.kalkulationsprogramm.service.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** Eigene Adressen dürfen nie auf die Sperrliste. Nur Dummy-Adressen. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EigeneAdressenTest {

    @Mock private EmailAbsenderRepository postfaecher;
    @Mock private SystemSettingsService einstellungen;

    private EigeneAdressen eigeneAdressen;

    @BeforeEach
    void setUp() {
        eigeneAdressen = new EigeneAdressen(postfaecher, einstellungen);
    }

    @Test
    void adresseEinesPostfachs() {
        given(postfaecher.existsByEmailAdresseIgnoreCase("buero@mustermann.example")).willReturn(true);

        assertThat(eigeneAdressen.istEigene(" buero@mustermann.example ")).isTrue();
    }

    @Test
    void loginEinesPostfachs() {
        given(postfaecher.existsByBenutzernameIgnoreCase("login@mustermann.example")).willReturn(true);

        assertThat(eigeneAdressen.istEigene("login@mustermann.example")).isTrue();
    }

    @Test
    void zugangUndAbsenderAusDenEinstellungen() {
        given(einstellungen.getSmtpUsername()).willReturn("smtp@mustermann.example");
        given(einstellungen.getImapUsername()).willReturn("imap@mustermann.example");
        given(einstellungen.getMailFromAddress()).willReturn("info@mustermann.example");

        assertThat(eigeneAdressen.istEigene("SMTP@Mustermann.example")).isTrue();
        assertThat(eigeneAdressen.istEigene("imap@mustermann.example")).isTrue();
        assertThat(eigeneAdressen.istEigene("info@mustermann.example")).isTrue();
    }

    @Test
    void fremdeAdresse() {
        assertThat(eigeneAdressen.istEigene("max@kunde.example")).isFalse();
    }

    @Test
    void ohneAdresseNichtsNachschlagen() {
        assertThat(eigeneAdressen.istEigene(null)).isFalse();
        assertThat(eigeneAdressen.istEigene("  ")).isFalse();
        verifyNoInteractions(postfaecher, einstellungen);
    }
}
