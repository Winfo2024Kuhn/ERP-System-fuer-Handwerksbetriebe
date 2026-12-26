package org.example.kalkulationsprogramm.service;

import org.example.email.EmailService;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.OooReplyLog;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.OooReplyLogRepository;
import org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitAuswahl;
import org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitSignatur;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class OutOfOfficeResponderTest {

    private AbwesenheitAuswahl auswahl;
    private EmailSignatureService emailSignatureService;
    private EmailService mailSender;
    private SystemSettingsService systemSettingsService;
    private OooReplyLogRepository replyLogRepository;
    private EmailAbsenderRepository postfachRepository;
    private PostfachVersandService versandService;
    private OutOfOfficeResponder responder;
    private EmailAbsender info;

    private static final Long INFO_ID = 5L;

    private static OutOfOfficeResponder.IncomingMail incoming(String from, String subject) {
        return mail(INFO_ID, from, subject, false, false, null, null, null);
    }

    private static OutOfOfficeResponder.IncomingMail mail(Long postfachId, String from, String subject,
            boolean spam, boolean newsletter, String autoSubmitted, String precedence, String listId) {
        return new OutOfOfficeResponder.IncomingMail(postfachId,
                from, subject, LocalDateTime.now(), spam, newsletter, autoSubmitted, precedence, listId);
    }

    private static EmailAbsender postfach(Long id, String adresse) {
        EmailAbsender p = new EmailAbsender();
        p.setId(id);
        p.setEmailAdresse(adresse);
        return p;
    }

    /** Versand über {@code postfach}: Absender-Adresse ist die des Postfachs. */
    private void versandUeber(EmailAbsender postfach) {
        when(versandService.versandUeber(postfach)).thenReturn(new PostfachVersandService.Versand(
                mailSender, postfach != null ? postfach.getEmailAdresse() : "standard@example.com", postfach));
    }

    private void verifyGesendet(String von, String an) throws Exception {
        verify(mailSender).sendEmailAndReturnMessageIdWithInline(eq(an), isNull(), eq(von),
                anyString(), anyString(), anyMap(), isNull(), isNull());
    }

    @BeforeEach
    void setup() {
        auswahl = mock(AbwesenheitAuswahl.class);
        emailSignatureService = mock(EmailSignatureService.class);
        mailSender = mock(EmailService.class);
        systemSettingsService = mock(SystemSettingsService.class);
        replyLogRepository = mock(OooReplyLogRepository.class);
        postfachRepository = mock(EmailAbsenderRepository.class);
        versandService = mock(PostfachVersandService.class);
        when(systemSettingsService.getSmtpUsername()).thenReturn("standard@example.com");
        when(replyLogRepository.existsByScheduleIdAndSenderAddressIgnoreCase(anyLong(), anyString()))
                .thenReturn(false);
        info = postfach(INFO_ID, "info@example.com");
        when(postfachRepository.findById(INFO_ID)).thenReturn(Optional.of(info));
        when(postfachRepository.existsByEmailAdresseIgnoreCase(anyString())).thenReturn(false);
        versandUeber(info);

        responder = new OutOfOfficeResponder(auswahl, new AbwesenheitSignatur(emailSignatureService),
                systemSettingsService, replyLogRepository, postfachRepository, versandService);
    }

    private OutOfOfficeSchedule activeSchedule() {
        OutOfOfficeSchedule s = new OutOfOfficeSchedule();
        s.setId(1L);
        s.setTitle("Betriebsurlaub");
        s.setStartAt(LocalDate.now().minusDays(1));
        s.setEndAt(LocalDate.now().plusDays(7));
        s.setActive(true);
        s.setSubjectTemplate("Automatische Antwort: {{title}}");
        s.setBodyTemplate("Ich bin von {{start}} bis {{ende}} nicht erreichbar.");
        return s;
    }

    @Test
    void sendsAutoReplyForKunde() throws Exception {
        OutOfOfficeSchedule schedule = activeSchedule();
        EmailSignature signature = new EmailSignature();
        signature.setId(99L);
        schedule.setSignature(signature);

        when(auswahl.finde(eq(Optional.of(info)), any())).thenReturn(Optional.of(schedule));
        when(emailSignatureService.renderSignatureHtmlForEmail(signature, null)).thenReturn("<div>LG</div>");
        when(emailSignatureService.buildInlineCidFileMap(signature)).thenReturn(Map.of());

        responder.handleIncomingEmail(incoming("kunde@kundenfirma.de", "Ihre Anfrage"));

        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(mailSender).sendEmailAndReturnMessageIdWithInline(eq("kunde@kundenfirma.de"), isNull(),
                eq("info@example.com"), subjectCaptor.capture(), bodyCaptor.capture(),
                eq(Map.<String, File>of()), isNull(), isNull());
        assertThat(subjectCaptor.getValue()).isEqualTo("Automatische Antwort: Abwesenheit").doesNotContain("Betriebsurlaub");
        assertThat(bodyCaptor.getValue()).contains("Ich bin von");
        assertThat(bodyCaptor.getValue()).contains("<div>LG</div>");

        ArgumentCaptor<OooReplyLog> logCaptor = ArgumentCaptor.forClass(OooReplyLog.class);
        verify(replyLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getScheduleId()).isEqualTo(1L);
        assertThat(logCaptor.getValue().getSenderAddress()).isEqualTo("kunde@kundenfirma.de");
    }

    @Test
    void skipsWhenNoSchedule() {
        when(auswahl.finde(eq(Optional.of(info)), any())).thenReturn(Optional.empty());

        responder.handleIncomingEmail(incoming("kunde@kundenfirma.de", "Anfrage"));

        verifyNoInteractions(mailSender);
    }

    @Test
    void skipsWhenSpam() {
        responder.handleIncomingEmail(mail(INFO_ID,
                "kunde@kundenfirma.de", "Test",
                true, false, null, null, null));

        verifyNoInteractions(mailSender);
        verifyNoInteractions(auswahl);
    }

    @Test
    void skipsWhenNewsletter() {
        responder.handleIncomingEmail(mail(INFO_ID,
                "kunde@kundenfirma.de", "Newsletter",
                false, true, null, null, null));

        verifyNoInteractions(mailSender);
        verifyNoInteractions(auswahl);
    }

    @Test
    void sendsAutoReplyEvenForUnknownExternalSender() throws Exception {
        // Auto-Reply geht an alle Absender, nicht nur an bekannte Kunden.
        OutOfOfficeSchedule schedule = activeSchedule();
        when(auswahl.finde(eq(Optional.of(info)), any())).thenReturn(Optional.of(schedule));

        responder.handleIncomingEmail(incoming("fremder@unbekannt.de", "Hallo"));

        verifyGesendet("info@example.com", "fremder@unbekannt.de");
    }

    @Test
    void skipsWhenAutoSubmittedHeaderPresent() {
        responder.handleIncomingEmail(mail(INFO_ID,
                "kunde@kundenfirma.de", "Re: Ihre Anfrage", 
                false, false, "auto-replied", null, null));

        verifyNoInteractions(mailSender);
        verifyNoInteractions(auswahl);
    }

    @Test
    void skipsWhenPrecedenceBulk() {
        responder.handleIncomingEmail(mail(INFO_ID,
                "kunde@kundenfirma.de", "Test",
                false, false, null, "bulk", null));

        verifyNoInteractions(mailSender);
    }

    @Test
    void skipsWhenListIdHeaderPresent() {
        responder.handleIncomingEmail(mail(INFO_ID,
                "kunde@kundenfirma.de", "Test",
                false, false, null, null, "<list.example.com>"));

        verifyNoInteractions(mailSender);
    }

    @Test
    void skipsWhenSenderIsSystemAddress() {
        responder.handleIncomingEmail(incoming("mailer-daemon@kundenfirma.de", "Bounce"));
        responder.handleIncomingEmail(incoming("noreply@kundenfirma.de", "Auto"));
        responder.handleIncomingEmail(incoming("postmaster@kundenfirma.de", "Sys"));

        verifyNoInteractions(mailSender);
    }

    @Test
    void skipsWhenSenderIsReservedTestDomain() {
        responder.handleIncomingEmail(incoming("kunde@example.com", "Test"));
        responder.handleIncomingEmail(incoming("user@subdomain.test", "Test"));
        responder.handleIncomingEmail(incoming("foo@localhost", "Test"));

        verifyNoInteractions(mailSender);
        verifyNoInteractions(auswahl);
    }

    @Test
    void skipsWhenAlreadyRepliedToSenderInThisSchedule() {
        OutOfOfficeSchedule schedule = activeSchedule();
        when(auswahl.finde(eq(Optional.of(info)), any())).thenReturn(Optional.of(schedule));
        when(replyLogRepository.existsByScheduleIdAndSenderAddressIgnoreCase(eq(1L), eq("kunde@kundenfirma.de")))
                .thenReturn(true);

        responder.handleIncomingEmail(incoming("kunde@kundenfirma.de", "Zweite Mail"));

        verifyNoInteractions(mailSender);
        verify(replyLogRepository, never()).save(any());
    }

    @Test
    void antwortetAusDemPostfachInDemDieMailAnkam() throws Exception {
        EmailAbsender max = postfach(7L, "max.mustermann@example.com");
        when(postfachRepository.findById(7L)).thenReturn(Optional.of(max));
        versandUeber(max);
        when(auswahl.finde(eq(Optional.of(max)), any())).thenReturn(Optional.of(activeSchedule()));

        responder.handleIncomingEmail(mail(7L, "kunde@kundenfirma.de", "Angebot", false, false, null, null, null));

        verifyGesendet("max.mustermann@example.com", "kunde@kundenfirma.de");
    }

    @Test
    void keineNotizFuerDiesesPostfach_keineAntwort() {
        EmailAbsender max = postfach(7L, "max.mustermann@example.com");
        when(postfachRepository.findById(7L)).thenReturn(Optional.of(max));
        when(auswahl.finde(eq(Optional.of(max)), any())).thenReturn(Optional.empty());

        responder.handleIncomingEmail(mail(7L, "kunde@kundenfirma.de", "Angebot", false, false, null, null, null));

        verifyNoInteractions(mailSender, versandService);
    }

    @Test
    void mailOhnePostfach_zaehltAlsHauptpostfach() throws Exception {
        info.setHauptpostfach(true);
        when(postfachRepository.findFirstByHauptpostfachTrueOrderByIdAsc()).thenReturn(Optional.of(info));
        when(auswahl.finde(eq(Optional.of(info)), any())).thenReturn(Optional.of(activeSchedule()));

        responder.handleIncomingEmail(mail(null, "kunde@kundenfirma.de", "Frage", false, false, null, null, null));

        verifyGesendet("info@example.com", "kunde@kundenfirma.de");
    }

    @Test
    void ohneJedesPostfach_greifenAlteNotizenUeberDasStandardKonto() throws Exception {
        when(postfachRepository.findFirstByHauptpostfachTrueOrderByIdAsc()).thenReturn(Optional.empty());
        when(auswahl.finde(eq(Optional.empty()), any())).thenReturn(Optional.of(activeSchedule()));
        versandUeber(null);

        responder.handleIncomingEmail(mail(null, "kunde@kundenfirma.de", "Frage", false, false, null, null, null));

        verifyGesendet("standard@example.com", "kunde@kundenfirma.de");
    }

    @Test
    void auslaufendesPostfach_antwortetNicht() {
        info.setLaeuftAus(true);

        responder.handleIncomingEmail(incoming("kunde@kundenfirma.de", "Frage"));

        verifyNoInteractions(mailSender, versandService, auswahl);
    }

    @Test
    void mailAusEigenemPostfach_bekommtKeineAntwort() {
        when(postfachRepository.existsByEmailAdresseIgnoreCase("max.mustermann@firma.de")).thenReturn(true);

        responder.handleIncomingEmail(incoming("Max Mustermann <max.mustermann@firma.de>", "Intern"));

        verifyNoInteractions(mailSender, versandService, auswahl);
    }

    @Test
    void mailVonDerAbsenderAdresseDesStandardKontos_bekommtKeineAntwort() {
        when(systemSettingsService.getMailFromAddress()).thenReturn("buero@firma.de");

        responder.handleIncomingEmail(incoming("Buero@Firma.de", "Intern"));

        verifyNoInteractions(mailSender, versandService, auswahl);
    }

    @Test
    void dollarUndBackslashImBetreffSindText() throws Exception {
        OutOfOfficeSchedule schedule = activeSchedule();
        schedule.setSubjectTemplate("Re: {{subject}}");
        schedule.setBodyTemplate("Zu {{subject}}: bin weg.");
        when(auswahl.finde(eq(Optional.of(info)), any())).thenReturn(Optional.of(schedule));

        responder.handleIncomingEmail(incoming("kunde@kundenfirma.de", "Angebot 500$ \\ $1"));

        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        verify(mailSender).sendEmailAndReturnMessageIdWithInline(anyString(), isNull(), anyString(),
                subjectCaptor.capture(), anyString(), anyMap(), isNull(), isNull());
        assertThat(subjectCaptor.getValue()).isEqualTo("Re: Angebot 500$ \\ $1");
    }

    @Test
    void versandFehler_wirdNichtAlsBeantwortetVermerkt() throws Exception {
        when(auswahl.finde(eq(Optional.of(info)), any())).thenReturn(Optional.of(activeSchedule()));
        when(mailSender.sendEmailAndReturnMessageIdWithInline(anyString(), any(), anyString(), anyString(),
                anyString(), anyMap(), any(), any())).thenThrow(new jakarta.mail.MessagingException("SMTP weg"));

        responder.handleIncomingEmail(incoming("kunde@kundenfirma.de", "Frage"));

        verify(replyLogRepository, never()).save(any());
    }

    private String[] gesendet(OutOfOfficeSchedule notiz, String fremderBetreff) throws Exception {
        when(auswahl.finde(eq(Optional.of(info)), any())).thenReturn(Optional.of(notiz));
        responder.handleIncomingEmail(incoming("kunde@kundenfirma.de", fremderBetreff));
        ArgumentCaptor<String> betreff = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailSender).sendEmailAndReturnMessageIdWithInline(anyString(), isNull(), anyString(),
                betreff.capture(), text.capture(), anyMap(), isNull(), isNull());
        return new String[] { betreff.getValue(), text.getValue() };
    }

    @Test
    void persoenlich_haengtDieAktuelleSignaturDesBenutzersAn() throws Exception {
        FrontendUserProfile max = new FrontendUserProfile();
        max.setId(3L);
        EmailSignature aktuelle = new EmailSignature();
        File logo = new File("logo.png");
        when(emailSignatureService.getDefaultForFrontendUser(3L)).thenReturn(Optional.of(aktuelle));
        when(emailSignatureService.renderSignatureHtmlForEmail(aktuelle, null)).thenReturn("<div>Max Mustermann</div>");
        when(emailSignatureService.buildInlineCidFileMap(aktuelle)).thenReturn(Map.of("logo", logo));
        OutOfOfficeSchedule notiz = activeSchedule();
        notiz.setBenutzer(max);
        notiz.setSignaturAnhaengen(true);

        assertThat(gesendet(notiz, "Frage")[1]).endsWith("<div>Max Mustermann</div>");
        verify(mailSender).sendEmailAndReturnMessageIdWithInline(anyString(), isNull(), anyString(), anyString(),
                anyString(), eq(Map.of("logo", logo)), isNull(), isNull());
        verify(emailSignatureService, never()).getSystemDefaultSignature();
    }

    @Test
    void betrieb_haengtDieSignaturFuerAutomatischeMailsAn() throws Exception {
        EmailSignature firma = new EmailSignature();
        when(emailSignatureService.getSystemDefaultSignature()).thenReturn(Optional.of(firma));
        when(emailSignatureService.renderSignatureHtmlForEmail(firma, null)).thenReturn("<div>Mustermann GmbH</div>");
        OutOfOfficeSchedule notiz = activeSchedule();
        notiz.setAllePostfaecher(true);
        notiz.setSignaturAnhaengen(true);

        assertThat(gesendet(notiz, "Frage")[1]).endsWith("<div>Mustermann GmbH</div>");
    }

    @Test
    void ohneHaken_oderOhneSignatur_gehtNurDerTextRaus() throws Exception {
        assertThat(gesendet(activeSchedule(), "Frage")[1]).endsWith("nicht erreichbar.</p>");
        verifyNoInteractions(emailSignatureService);
    }

    @Test
    void grundDerAbwesenheitGehtNieRaus() throws Exception {
        OutOfOfficeSchedule notiz = activeSchedule();
        notiz.setTitle("Knie-OP");
        notiz.setSubjectTemplate("{{subject}}");
        notiz.setBodyTemplate("<p>Ich bin nicht da.</p>");

        String[] mail = gesendet(notiz, null);

        assertThat(mail[0]).isEqualTo("Automatische Antwort");
        assertThat(mail[1]).doesNotContain("Knie");
    }

    @Test
    void htmlImFremdenBetreffBleibtText() throws Exception {
        OutOfOfficeSchedule notiz = activeSchedule();
        notiz.setBodyTemplate("<p>Zu {{subject}}</p>");

        assertThat(gesendet(notiz, "<a href=\"https://boese.example\">Klick</a>")[1]).doesNotContain("<a ").contains("&lt;a ");
    }

    @Test
    void abgelaufeneSchaltetDieAuswahlAus() {
        when(auswahl.schalteAbgelaufeneAus()).thenReturn(2);

        assertThat(responder.deactivateExpiredSchedules()).isEqualTo(2);
    }
}
