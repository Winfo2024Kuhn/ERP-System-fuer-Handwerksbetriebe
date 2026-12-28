package org.example.kalkulationsprogramm.service.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.service.EmailOutboundPersistenceService;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;

/** Mail zu einer Anfrage verschicken und im Verlauf der Anfrage ablegen. */
@ExtendWith(OutputCaptureExtension.class)
class AnfrageMailVersandTest {

    private static final AnfrageMailVersand.Mail MAIL =
            new AnfrageMailVersand.Mail("max@example.com", "Betreff", "<p>Hallo</p>");

    private final EmailSignatureService signatur = mock(EmailSignatureService.class);
    private final SystemSettingsService einstellungen = mock(SystemSettingsService.class);
    private final SmtpVersandFabrik fabrik = mock(SmtpVersandFabrik.class);
    private final EmailOutboundPersistenceService ablage = mock(EmailOutboundPersistenceService.class);
    private final EmailService smtp = mock(EmailService.class);
    private final AnfrageMailVersand versand = new AnfrageMailVersand(einstellungen, signatur, fabrik, ablage);
    private final Anfrage anfrage = new Anfrage();

    @BeforeEach
    void setUp() throws Exception {
        versand.retryPauseMillis = 0L;
        anfrage.setId(42L);
        given(einstellungen.isSmtpConfigured()).willReturn(true);
        given(einstellungen.getMailFromAddress()).willReturn("kontakt@example.com");
        given(einstellungen.getMailAbsenderName()).willReturn("Musterbau");
        given(signatur.appendSystemSignatureIfConfigured(anyString())).willAnswer(i -> i.getArgument(0) + "<b>Signatur</b>");
        given(fabrik.ausSystemEinstellungen()).willReturn(smtp);
        given(smtp.mitAbsenderName(any())).willReturn(smtp);
        given(smtp.mitZeitlimit(any())).willReturn(smtp);
        given(smtp.sendEmailAndReturnMessageId(any(), any(), any(), any(), any(), any(), any()))
                .willReturn("<id@example.com>");
    }

    @Test
    void verschicktMitSignaturAbsendernameUndLegtDieMailAnDerAnfrageAb() throws Exception {
        assertThat(versand.versende(anfrage, MAIL)).isTrue();

        verify(smtp).mitAbsenderName("Musterbau");
        verify(smtp, never()).mitZeitlimit(any());
        verify(smtp).sendEmailAndReturnMessageId("max@example.com", null, "kontakt@example.com", "Betreff",
                "<p>Hallo</p><b>Signatur</b>", null, null);
        ArgumentCaptor<Email> gespeichert = ArgumentCaptor.forClass(Email.class);
        verify(ablage).speichereOutEmail(gespeichert.capture());
        Email mail = gespeichert.getValue();
        assertThat(mail.getAnfrage()).isSameAs(anfrage);
        assertThat(mail.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.ANFRAGE);
        assertThat(mail.getDirection()).isEqualTo(EmailDirection.OUT);
        assertThat(mail.getMessageId()).isEqualTo("<id@example.com>");
        assertThat(mail.getRecipient()).isEqualTo("max@example.com");
        assertThat(mail.getFromAddress()).isEqualTo("kontakt@example.com");
        assertThat(mail.getFromAnzeigename()).isEqualTo("Musterbau");
        assertThat(mail.getSubject()).isEqualTo("Betreff");
        assertThat(mail.getHtmlBody()).isEqualTo("<p>Hallo</p><b>Signatur</b>");
        assertThat(mail.getBody()).contains("Hallo");
        assertThat(mail.isRead()).isTrue();
        assertThat(mail.getSentAt()).isNotNull();
        assertThat(mail.getImapFolder()).isNull();
        assertThat(mail.isAutomatischeBestaetigung()).isFalse();
    }

    @Test
    void automatischeBestaetigungUndZeitlimitWerdenUebernommen() {
        assertThat(versand.versende(anfrage, MAIL.alsAutomatischeBestaetigung().mitZeitlimit(Duration.ofSeconds(20)))).isTrue();

        verify(smtp).mitZeitlimit(Duration.ofSeconds(20));
        ArgumentCaptor<Email> gespeichert = ArgumentCaptor.forClass(Email.class);
        verify(ablage).speichereOutEmail(gespeichert.capture());
        assertThat(gespeichert.getValue().isAutomatischeBestaetigung()).isTrue();
    }

    @Test
    void ohneMailserverWirdNichtsVerschickt() {
        given(einstellungen.isSmtpConfigured()).willReturn(false);

        assertThat(versand.versende(anfrage, MAIL)).isFalse();

        verify(fabrik, never()).ausSystemEinstellungen();
        verify(ablage, never()).speichereOutEmail(any());
    }

    @Test
    void imLogStehenNurDieArtenVonFehlerUndUrsache(CapturedOutput log) throws Exception {
        given(smtp.sendEmailAndReturnMessageId(any(), any(), any(), any(), any(), any(), any()))
                .willThrow(new RuntimeException("Fehler bei max@example.com",
                        new jakarta.mail.SendFailedException("abgelehnt: max@example.com")));

        assertThat(versand.versende(anfrage, MAIL)).isFalse();

        assertThat(log).contains("RuntimeException, Ursache SendFailedException")
                .doesNotContain("max@example.com", "abgelehnt");
    }

    @Test
    void fehlerBeimVersandMeldetFalseUndLegtNichtsAb() throws Exception {
        given(smtp.sendEmailAndReturnMessageId(any(), any(), any(), any(), any(), any(), any()))
                .willThrow(new jakarta.mail.SendFailedException("Invalid Addresses"));

        assertThat(versand.versende(anfrage, MAIL)).isFalse();

        verify(ablage, never()).speichereOutEmail(any());
    }

    /** Die Mail ist beim Empfänger; ein Datenbankfehler danach macht aus dem Versand keinen Fehlschlag. */
    @Test
    void dreiVersucheBeimAblegenDannGiltDieMailTrotzdemAlsVerschickt() {
        doThrow(new RuntimeException("DB down")).when(ablage).speichereOutEmail(any());

        assertThat(versand.versende(anfrage, MAIL)).isTrue();

        verify(ablage, times(3)).speichereOutEmail(any());
    }

    /** Der IMAP-Import hält Sperren auf der E-Mail-Tabelle: Der zweite Versuch legt die Mail ab. */
    @Test
    void ablegenWirdBeiSperreWiederholt() {
        doThrow(new PessimisticLockingFailureException("Lock wait timeout"))
                .doNothing().when(ablage).speichereOutEmail(any());

        assertThat(versand.versende(anfrage, MAIL)).isTrue();

        verify(ablage, times(2)).speichereOutEmail(any());
    }

    @Test
    void schonAbgelegteMailWirdNichtDoppeltGespeichert() {
        given(ablage.existsByMessageId("<id@example.com>")).willReturn(true);

        assertThat(versand.versende(anfrage, MAIL)).isTrue();

        verify(ablage, never()).speichereOutEmail(any());
    }

    @Test
    void gleichzeitigAnderswoAbgelegtBeendetDieVersuche() {
        doThrow(new DataIntegrityViolationException("duplicate message_id")).when(ablage).speichereOutEmail(any());

        assertThat(versand.versende(anfrage, MAIL)).isTrue();

        verify(ablage, times(1)).speichereOutEmail(any());
    }

    @Test
    void ohneMessageIdGibtEsKeinenEintrag() throws Exception {
        given(smtp.sendEmailAndReturnMessageId(any(), any(), any(), any(), any(), any(), any())).willReturn(null);

        assertThat(versand.versende(anfrage, MAIL)).isTrue();

        verify(ablage, never()).speichereOutEmail(any());
    }
}
