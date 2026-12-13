package org.example.kalkulationsprogramm.service.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** Die Fabrik baut den Versand aus den gespeicherten SMTP-Einstellungen, mit Kopie in „Gesendet“. */
@ExtendWith(MockitoExtension.class)
class SmtpVersandFabrikTest {

    @Mock
    SystemSettingsService settings;
    @Mock
    SentMailArchiver archiver;

    @Test
    void bautVersandAusDenSystemEinstellungen() {
        when(settings.getSmtpHost()).thenReturn("smtp.example.com");
        when(settings.getSmtpPort()).thenReturn(587);
        when(settings.getSmtpUsername()).thenReturn("buero@example.com");
        when(settings.getSmtpPassword()).thenReturn("test-passwort");

        var versand = new SmtpVersandFabrik(settings, archiver).ausSystemEinstellungen();

        assertThat(ReflectionTestUtils.getField(versand, "host")).isEqualTo("smtp.example.com");
        assertThat(ReflectionTestUtils.getField(versand, "port")).isEqualTo(587);
        assertThat(ReflectionTestUtils.getField(versand, "username")).isEqualTo("buero@example.com");
        assertThat(ReflectionTestUtils.getField(versand, "sentCopyHandler")).isSameAs(archiver);
    }

    @Test
    void jederAufrufBekommtEinenEigenenVersand() {
        var fabrik = new SmtpVersandFabrik(settings, archiver);
        assertThat(fabrik.ausSystemEinstellungen()).isNotSameAs(fabrik.ausSystemEinstellungen());
    }
}
