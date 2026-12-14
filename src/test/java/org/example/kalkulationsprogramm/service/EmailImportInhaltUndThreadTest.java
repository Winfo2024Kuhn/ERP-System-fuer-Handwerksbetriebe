package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.SeenSenderDomainRepository;
import org.example.kalkulationsprogramm.service.mail.PostfachZugangService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.sun.mail.imap.IMAPFolder;

import jakarta.activation.DataHandler;
import jakarta.mail.Message;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;

/**
 * Import einer Mail mit echtem MIME-Aufbau: Text- und HTML-Inhalt ({@link EmailNachrichtLeser}),
 * Anhänge auf der Platte ({@link EmailAnhangSpeicher}) und Verknüpfung mit der Original-Mail über
 * In-Reply-To/References samt geerbter Zuordnung ({@link EmailThreadZuordnung}). Entstanden als
 * Charakterisierungstest, bevor diese Teile aus {@link EmailImportService} in eigene Klassen
 * wanderten – der Import muss danach genau dasselbe tun. Nur Dummy-Daten.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmailImportInhaltUndThreadTest {

    @Mock private EmailRepository emailRepository;
    @Mock private EmailAttachmentRepository attachmentRepository;
    @Mock private EmailAutoAssignmentService emailAutoAssignmentService;
    @Mock private EmailAttachmentProcessingService emailAttachmentProcessingService;
    @Mock private org.example.kalkulationsprogramm.service.einordnung.EinordnungService einordnungService;
    @Mock private SteuerberaterEmailProcessingService steuerberaterEmailProcessingService;
    @Mock private LieferantEmailResolver lieferantEmailResolver;
    @Mock private SystemSettingsService systemSettingsService;
    @Mock private OutOfOfficeResponder outOfOfficeResponder;
    @Mock private BounceErkennungService bounceErkennungService;
    @Mock private SeenSenderDomainRepository seenSenderDomainRepository;
    @Mock private PostfachZugangService postfachZugangService;
    @Mock private PostfachService postfachService;
    @Mock private EmailAbsenderRepository emailAbsenderRepository;

    @TempDir Path anhangOrdner;

    private EmailImportService service;
    private final IMAPFolder ordner = mock(IMAPFolder.class);
    private final Session session = Session.getInstance(new Properties());

    @BeforeEach
    void aufbauen() throws Exception {
        service = new EmailImportService(emailRepository, emailAutoAssignmentService,
                emailAttachmentProcessingService, einordnungService, steuerberaterEmailProcessingService,
                systemSettingsService, outOfOfficeResponder,
                bounceErkennungService, seenSenderDomainRepository, postfachZugangService, postfachService,
                emailAbsenderRepository,
                new EmailThreadZuordnung(emailRepository, lieferantEmailResolver, systemSettingsService,
                        emailAbsenderRepository, 500),
                new EmailAnhangSpeicher(attachmentRepository, anhangOrdner.toString()),
                new EmailAusNachricht(lieferantEmailResolver, java.time.Clock.systemDefaultZone()),
                new EmailPostfachErgaenzung(emailRepository, emailAbsenderRepository, outOfOfficeResponder));
        when(ordner.getFullName()).thenReturn("INBOX");
        when(ordner.getUID(any())).thenReturn(7L);
        when(emailRepository.save(any(Email.class))).thenAnswer(inv -> {
            Email e = inv.getArgument(0);
            if (e.getId() == null) {
                e.setId(500L);
            }
            return e;
        });
        when(steuerberaterEmailProcessingService.processSteuerberaterEmail(any())).thenReturn(false);
    }

    @Nested
    class Inhalt {

        @Test
        @DisplayName("Text, HTML, kodierter Anhang-Name und Inline-Bild landen in Mail und Ablage")
        void textHtmlUndAnhaenge() throws Exception {
            MimeMultipart alternative = new MimeMultipart("alternative");
            MimeBodyPart text = new MimeBodyPart();
            text.setText("Hallo Max", "UTF-8");
            alternative.addBodyPart(text);
            MimeBodyPart html = new MimeBodyPart();
            html.setContent("<p>Hallo Max</p>", "text/html; charset=UTF-8");
            alternative.addBodyPart(html);
            MimeBodyPart inhalt = new MimeBodyPart();
            inhalt.setContent(alternative);

            MimeBodyPart pdf = new MimeBodyPart();
            pdf.setDataHandler(new DataHandler(new ByteArrayDataSource("PDF-Inhalt".getBytes(StandardCharsets.UTF_8),
                    "application/pdf")));
            pdf.setFileName("=?iso-8859-1?Q?Stahltr=E4ger.pdf?=");
            pdf.setDisposition(Part.ATTACHMENT);

            MimeBodyPart logo = new MimeBodyPart();
            logo.setDataHandler(new DataHandler(new ByteArrayDataSource(new byte[] { 1, 2, 3 }, "image/png")));
            logo.setFileName("logo.png");
            logo.setDisposition(Part.INLINE);
            logo.setContentID("<logo123>");

            MimeMultipart gemischt = new MimeMultipart("mixed");
            gemischt.addBodyPart(inhalt);
            gemischt.addBodyPart(pdf);
            gemischt.addBodyPart(logo);

            Message msg = nachricht("<anhang@example.org>", "Lieferschein Treppe", gemischt, null, null);

            assertThat(service.importMessage(msg, ordner, EmailDirection.IN)).isTrue();

            ArgumentCaptor<Email> gespeichert = ArgumentCaptor.forClass(Email.class);
            verify(emailRepository, org.mockito.Mockito.atLeastOnce()).save(gespeichert.capture());
            Email email = gespeichert.getAllValues().getFirst();
            assertThat(email.getBody()).isEqualTo("Hallo Max");
            assertThat(email.getHtmlBody()).isEqualTo("<p>Hallo Max</p>");

            ArgumentCaptor<EmailAttachment> anhaenge = ArgumentCaptor.forClass(EmailAttachment.class);
            verify(attachmentRepository, org.mockito.Mockito.times(2)).save(anhaenge.capture());
            EmailAttachment stahl = anhaenge.getAllValues().get(0);
            assertThat(stahl.getOriginalFilename()).isEqualTo("Stahlträger.pdf");
            assertThat(stahl.getStoredFilename()).endsWith("_Stahltr_ger.pdf");
            assertThat(stahl.getMimeType()).startsWith("application/pdf");
            assertThat(stahl.getInlineAttachment()).isFalse();
            assertThat(stahl.getSizeBytes()).isEqualTo(10L);
            assertThat(stahl.getContentId()).isNull();
            assertThat(Files.readString(anhangOrdner.resolve(stahl.getStoredFilename()))).isEqualTo("PDF-Inhalt");
            EmailAttachment bild = anhaenge.getAllValues().get(1);
            assertThat(bild.getOriginalFilename()).isEqualTo("logo.png");
            assertThat(bild.getInlineAttachment()).isTrue();
            assertThat(bild.getContentId()).isEqualTo("logo123");
            assertThat(email.getAttachments()).containsExactly(stahl, bild);
        }

        @Test
        @DisplayName("Reine HTML-Mail ohne Multipart landet im HTML-Feld")
        void reineHtmlMail() throws Exception {
            Message msg = nachricht("<html@example.org>", "Angebot", "<b>Angebot</b>", null, null);

            service.importMessage(msg, ordner, EmailDirection.IN);

            ArgumentCaptor<Email> gespeichert = ArgumentCaptor.forClass(Email.class);
            verify(emailRepository, org.mockito.Mockito.atLeastOnce()).save(gespeichert.capture());
            assertThat(gespeichert.getAllValues().getFirst().getHtmlBody()).isEqualTo("<b>Angebot</b>");
            assertThat(gespeichert.getAllValues().getFirst().getBody()).isNull();
            verify(attachmentRepository, never()).save(any());
        }
    }

    @Nested
    class Verknuepfung {

        private Email original(long id, String messageId) {
            Email e = new Email();
            e.setId(id);
            e.setMessageId(messageId);
            e.setZuordnungTyp(EmailZuordnungTyp.KEINE);
            e.setReplies(new ArrayList<>());
            return e;
        }

        @Test
        @DisplayName("In-Reply-To geht vor References, die Mail erbt das Projekt")
        void inReplyToVorReferencesErbtProjekt() throws Exception {
            Email ausReferences = original(1L, "<b@example.org>");
            Email ausInReplyTo = original(2L, "<a@example.org>");
            Projekt projekt = new Projekt();
            projekt.setId(11L);
            ausInReplyTo.assignToProjekt(projekt);
            when(emailRepository.findByMessageIdIn(List.of("<a@example.org>", "<b@example.org>", "<c@example.org>")))
                    .thenReturn(List.of(ausReferences, ausInReplyTo));

            Message msg = nachricht("<antwort@example.org>", "AW: Treppe", "Danke", "<a@example.org>",
                    "<b@example.org>  <a@example.org>\t<c@example.org>");
            service.importMessage(msg, ordner, EmailDirection.IN);

            Email email = gespeicherteMail();
            assertThat(email.getParentEmail()).isSameAs(ausInReplyTo);
            assertThat(email.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.PROJEKT);
            assertThat(email.getProjekt()).isSameAs(projekt);
            verify(emailRepository, never()).findRecentBefore(any(), any());
        }

        @Test
        @DisplayName("Absender-Domain eines Lieferanten geht vor dem Projekt des Originals")
        void lieferantenDomainVorProjekt() throws Exception {
            Email projektMail = original(3L, "<p@example.org>");
            Projekt projekt = new Projekt();
            projekt.setId(12L);
            projektMail.assignToProjekt(projekt);
            Lieferanten lieferant = new Lieferanten();
            lieferant.setId(21L);
            lieferant.setLieferantenname("Mustermann Metall GmbH");
            when(emailRepository.findByMessageIdIn(List.of("<p@example.org>"))).thenReturn(List.of(projektMail));
            when(lieferantEmailResolver.findeLieferant("max.mustermann@lieferant.example")).thenReturn(java.util.Optional.of(lieferant));

            Message msg = nachricht("<rechnung@example.org>", "AW: Bestellung", "Rechnung anbei",
                    "<p@example.org>", null);
            service.importMessage(msg, ordner, EmailDirection.IN);

            Email email = gespeicherteMail();
            assertThat(email.getParentEmail()).isSameAs(projektMail);
            assertThat(email.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.LIEFERANT);
            assertThat(email.getLieferant()).isSameAs(lieferant);
        }

        @Test
        @DisplayName("Ist das Original nur einem Lieferanten zugeordnet, erbt die Antwort ihn")
        void lieferantDesOriginalsWirdUebernommen() throws Exception {
            Email lieferantenMail = original(4L, "<l@example.org>");
            Lieferanten lieferant = new Lieferanten();
            lieferant.setId(22L);
            lieferantenMail.assignToLieferant(lieferant);
            when(emailRepository.findByMessageIdIn(List.of("<l@example.org>"))).thenReturn(List.of(lieferantenMail));

            Message msg = nachricht("<folge@example.org>", "AW: Lieferung", "Passt", null, "<l@example.org>");
            service.importMessage(msg, ordner, EmailDirection.IN);

            Email email = gespeicherteMail();
            assertThat(email.getParentEmail()).isSameAs(lieferantenMail);
            assertThat(email.getLieferant()).isSameAs(lieferant);
            verify(lieferantEmailResolver, never()).findeLieferant(any());
        }

        @Test
        @DisplayName("Unbekannte Bezüge und kein Antwort-Betreff: keine Verknüpfung")
        void unbekannteBezuegeOhneVerknuepfung() throws Exception {
            when(emailRepository.findByMessageIdIn(any())).thenReturn(List.of());

            Message msg = nachricht("<neu@example.org>", "Anfrage Geländer", "Hallo", "<weg@example.org>", null);
            service.importMessage(msg, ordner, EmailDirection.IN);

            assertThat(gespeicherteMail().getParentEmail()).isNull();
            verify(emailRepository, never()).findRecentBefore(any(), any());
        }

        private Email gespeicherteMail() {
            ArgumentCaptor<Email> gespeichert = ArgumentCaptor.forClass(Email.class);
            verify(emailRepository, org.mockito.Mockito.atLeastOnce()).save(gespeichert.capture());
            return gespeichert.getAllValues().getFirst();
        }
    }

    @Nested
    class Kopfzeilen {

        private Message mitKopfzeilen(java.util.Map<String, List<String>> kopfzeilen) throws Exception {
            MimeMessage entwurf = new MimeMessage(session) {
                @Override
                protected void updateMessageID() throws jakarta.mail.MessagingException {
                    setHeader("Message-ID", "<kopf@example.org>");
                }
            };
            entwurf.setFrom(new InternetAddress("max.mustermann@kunde.example"));
            entwurf.setRecipients(Message.RecipientType.TO,
                    "info@musterbetrieb.example, Erika Mustermann <erika@musterbetrieb.example>");
            entwurf.setRecipients(Message.RecipientType.CC, "buero@musterbetrieb.example");
            entwurf.setSubject("Anfrage Carport", "UTF-8");
            entwurf.setSentDate(new Date(1_790_000_000_000L));
            entwurf.setText("Hallo", "UTF-8");
            kopfzeilen.forEach((name, werte) -> werte.forEach(w -> {
                try {
                    entwurf.addHeader(name, w);
                } catch (jakarta.mail.MessagingException e) {
                    throw new IllegalStateException(e);
                }
            }));
            entwurf.saveChanges();
            ByteArrayOutputStream roh = new ByteArrayOutputStream();
            entwurf.writeTo(roh);
            return new MimeMessage(session, new ByteArrayInputStream(roh.toByteArray()));
        }

        private Email gespeicherteMail() {
            ArgumentCaptor<Email> gespeichert = ArgumentCaptor.forClass(Email.class);
            verify(emailRepository, org.mockito.Mockito.atLeastOnce()).save(gespeichert.capture());
            return gespeichert.getAllValues().getFirst();
        }

        @Test
        @DisplayName("Absender, Empfänger, Kopie, Antwort-an, Prüfergebnisse, Betreff und Datum landen in der Mail")
        void kopfzeilenWerdenUebernommen() throws Exception {
            Message msg = mitKopfzeilen(java.util.Map.of(
                    "Reply-To", List.of("antwort@kunde.example"),
                    "Authentication-Results", List.of("mx1; spf=pass", "mx2; dkim=pass")));

            assertThat(service.importMessage(msg, ordner, EmailDirection.IN)).isTrue();

            Email email = gespeicherteMail();
            assertThat(email.getMessageId()).isEqualTo("<kopf@example.org>");
            assertThat(email.getImapFolder()).isEqualTo("INBOX");
            assertThat(email.getImapUid()).isEqualTo(7L);
            assertThat(email.getFromAddress()).isEqualTo("max.mustermann@kunde.example");
            assertThat(email.getRecipient()).isEqualTo("info@musterbetrieb.example, erika@musterbetrieb.example");
            assertThat(email.getCc()).isEqualTo("buero@musterbetrieb.example");
            assertThat(email.getReplyToAddress()).isEqualTo("antwort@kunde.example");
            assertThat(email.getAuthenticationResults()).contains("spf=pass").contains("\n").contains("dkim=pass");
            assertThat(email.getSubject()).isEqualTo("Anfrage Carport");
            assertThat(email.getSentAt()).isEqualTo(java.time.LocalDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(1_790_000_000_000L), java.time.ZoneId.systemDefault()));
            assertThat(email.isRead()).isFalse();
            assertThat(email.isNewsletter()).isFalse();
        }

        @Test
        @DisplayName("Ohne Antwort-an-Kopfzeile bleibt das Feld leer, lange Prüfergebnisse werden gekürzt")
        void ohneReplyToUndLangeAuthResults() throws Exception {
            Message msg = mitKopfzeilen(java.util.Map.of("Authentication-Results", List.of("x".repeat(2500))));

            service.importMessage(msg, ordner, EmailDirection.IN);

            Email email = gespeicherteMail();
            assertThat(email.getReplyToAddress()).isNull();
            assertThat(email.getAuthenticationResults()).hasSize(2000);
        }

        @Test
        @DisplayName("Gesendete Mails gelten als gelesen")
        void gesendeteMailIstGelesen() throws Exception {
            service.importMessage(mitKopfzeilen(java.util.Map.of()), ordner, EmailDirection.OUT);

            assertThat(gespeicherteMail().isRead()).isTrue();
        }

        @Test
        @DisplayName("Abmelde-Kopfzeile geht als Hinweis an die Einordnung, außer der Absender ist Lieferant")
        void newsletterNurOhneLieferant() throws Exception {
            Message msg = mitKopfzeilen(java.util.Map.of("List-Unsubscribe", List.of("<mailto:ab@kunde.example>")));
            service.importMessage(msg, ordner, EmailDirection.IN);
            Email mail = gespeicherteMail();
            verify(einordnungService).ordneAutomatischEin(mail,
                    new org.example.kalkulationsprogramm.service.einordnung.ImportHinweise(true, false, true, false));
        }

        @Test
        @DisplayName("Spam-Kennzeichnung des Anbieters geht als Hinweis an die Einordnung")
        void anbieterSpamGehtAlsHinweisMit() throws Exception {
            Message msg = mitKopfzeilen(java.util.Map.of("X-Spam-Flag", List.of("YES")));
            service.importMessage(msg, ordner, EmailDirection.IN);
            Email mail = gespeicherteMail();
            verify(einordnungService).ordneAutomatischEin(mail,
                    new org.example.kalkulationsprogramm.service.einordnung.ImportHinweise(false, true, true, false));
        }

        @Test
        @DisplayName("Abmelde-Kopfzeile von einer Lieferanten-Domain: kein Newsletter")
        void lieferantenMailMitAbmeldungKeinNewsletter() throws Exception {
            when(lieferantEmailResolver.istLieferantenAdresse("max.mustermann@kunde.example")).thenReturn(true);
            Message msg = mitKopfzeilen(java.util.Map.of("List-Unsubscribe", List.of("<mailto:ab@kunde.example>")));
            service.importMessage(msg, ordner, EmailDirection.IN);
            Email mail = gespeicherteMail();
            verify(einordnungService).ordneAutomatischEin(mail,
                    new org.example.kalkulationsprogramm.service.einordnung.ImportHinweise(false, false, true, false));
        }

        @Test
        @DisplayName("Jede Mail wird gespeichert und genau einmal eingeordnet – auch von gesperrten Absendern")
        void jedeMailWirdGespeichertUndEingeordnet() throws Exception {
            assertThat(service.importMessage(mitKopfzeilen(java.util.Map.of()), ordner, EmailDirection.IN)).isTrue();
            verify(einordnungService, times(1)).ordneAutomatischEin(any(), any());
            assertThat(gespeicherteMail().getFromAddress()).isEqualTo("max.mustermann@kunde.example");
        }
    }

    @Nested
    class LieferantUeberAnsprechpartner {

        private Lieferanten musterstahl;

        /** Import mit echtem Resolver: Musterstahl kennt „musterstahl-handel.example“ nur über Max. */
        private EmailImportService echterImport() {
            LieferantenRepository lieferanten = mock(LieferantenRepository.class);
            org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository personen =
                    mock(org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository.class);
            musterstahl = new Lieferanten();
            musterstahl.setId(30L);
            musterstahl.setLieferantenname("Musterstahl GmbH");
            musterstahl.setKundenEmails(new java.util.ArrayList<>(List.of("info@musterstahl.example")));
            when(lieferanten.findAllWithEmails()).thenReturn(List.of(musterstahl));
            when(lieferanten.findById(30L)).thenReturn(java.util.Optional.of(musterstahl));
            when(personen.findeAlleAdressen())
                .thenReturn(java.util.List.of(new org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse(
                        30L, "max@musterstahl-handel.example", "Innendienst")));
            LieferantEmailResolver resolver = new LieferantEmailResolver(lieferanten, personen,
                org.mockito.Mockito.mock(EigeneMailDomains.class));
            resolver.refresh();
            EmailAutoAssignmentService zuordnung = new EmailAutoAssignmentService(emailRepository, resolver,
                    mock(org.example.kalkulationsprogramm.repository.ProjektRepository.class),
                    mock(org.example.kalkulationsprogramm.repository.AnfrageRepository.class),
                    mock(EmailKiClassificationService.class));
            return new EmailImportService(emailRepository, zuordnung,
                    emailAttachmentProcessingService, einordnungService, steuerberaterEmailProcessingService,
                    systemSettingsService, outOfOfficeResponder,
                    bounceErkennungService, seenSenderDomainRepository, postfachZugangService, postfachService,
                    emailAbsenderRepository,
                    new EmailThreadZuordnung(emailRepository, resolver, systemSettingsService,
                            emailAbsenderRepository, 500),
                    new EmailAnhangSpeicher(attachmentRepository, anhangOrdner.toString()),
                    new EmailAusNachricht(resolver, java.time.Clock.systemDefaultZone()),
                    new EmailPostfachErgaenzung(emailRepository, emailAbsenderRepository, outOfOfficeResponder));
        }

        private Message vonMax(String inReplyTo) throws Exception {
            MimeMessage entwurf = new MimeMessage(session) {
                @Override
                protected void updateMessageID() throws jakarta.mail.MessagingException {
                    setHeader("Message-ID", "<rechnung-handel@example.org>");
                }
            };
            entwurf.setFrom(new InternetAddress("Max Mustermann <rechnung@musterstahl-handel.example>"));
            entwurf.setRecipients(Message.RecipientType.TO, "info@musterbetrieb.example");
            entwurf.setSubject("Rechnung 4711", "UTF-8");
            entwurf.setSentDate(new Date(1_790_000_000_000L));
            entwurf.setText("Rechnung anbei", "UTF-8");
            if (inReplyTo != null) {
                entwurf.setHeader("In-Reply-To", inReplyTo);
            }
            entwurf.saveChanges();
            return entwurf;
        }

        @Test
        @DisplayName("Mail von einer Domain, die nur ein Ansprechpartner kennt: Lieferant zugeordnet, Anhänge eingelesen")
        void importOrdnetZuUndLiestDokumenteEin() throws Exception {
            EmailImportService echt = echterImport();

            echt.importMessage(vonMax(null), ordner, EmailDirection.IN);

            ArgumentCaptor<Email> verarbeitet = ArgumentCaptor.forClass(Email.class);
            verify(emailAttachmentProcessingService).processLieferantAttachments(verarbeitet.capture());
            assertThat(verarbeitet.getValue().getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.LIEFERANT);
            assertThat(verarbeitet.getValue().getLieferant()).isSameAs(musterstahl);
        }

        @Test
        @DisplayName("Antwort im Projekt-Verlauf von dieser Domain: Lieferant hat Vorrang, Anhänge eingelesen")
        void antwortImProjektVerlaufGehtAnDenLieferanten() throws Exception {
            EmailImportService echt = echterImport();
            Email projektMail = new Email();
            projektMail.setId(3L);
            projektMail.setMessageId("<p@example.org>");
            projektMail.setZuordnungTyp(EmailZuordnungTyp.KEINE);
            projektMail.setReplies(new ArrayList<>());
            Projekt projekt = new Projekt();
            projekt.setId(12L);
            projektMail.assignToProjekt(projekt);
            when(emailRepository.findByMessageIdIn(List.of("<p@example.org>"))).thenReturn(List.of(projektMail));

            echt.importMessage(vonMax("<p@example.org>"), ordner, EmailDirection.IN);

            ArgumentCaptor<Email> verarbeitet = ArgumentCaptor.forClass(Email.class);
            verify(emailAttachmentProcessingService).processLieferantAttachments(verarbeitet.capture());
            assertThat(verarbeitet.getValue().getLieferant()).isSameAs(musterstahl);
            assertThat(verarbeitet.getValue().getProjekt()).isNull();
        }
    }

    /**
     * Baut eine Nachricht wie vom Server: einmal geschrieben und wieder eingelesen, damit alle
     * MIME-Kopfzeilen so aussehen wie bei einer echten Mail.
     */
    private Message nachricht(String messageId, String betreff, Object inhalt, String inReplyTo, String references)
            throws Exception {
        MimeMessage entwurf = new MimeMessage(session) {
            @Override
            protected void updateMessageID() throws jakarta.mail.MessagingException {
                setHeader("Message-ID", messageId);
            }
        };
        entwurf.setFrom(new InternetAddress("max.mustermann@lieferant.example"));
        entwurf.setRecipients(Message.RecipientType.TO, "info@musterbetrieb.example");
        entwurf.setSubject(betreff, "UTF-8");
        entwurf.setSentDate(new Date(1_790_000_000_000L));
        if (inhalt instanceof MimeMultipart multipart) {
            entwurf.setContent(multipart);
        } else if (inhalt.toString().startsWith("<")) {
            entwurf.setContent(inhalt, "text/html; charset=UTF-8");
        } else {
            entwurf.setText(inhalt.toString(), "UTF-8");
        }
        if (inReplyTo != null) {
            entwurf.setHeader("In-Reply-To", inReplyTo);
        }
        if (references != null) {
            entwurf.setHeader("References", references);
        }
        entwurf.saveChanges();
        ByteArrayOutputStream roh = new ByteArrayOutputStream();
        entwurf.writeTo(roh);
        return new MimeMessage(session, new ByteArrayInputStream(roh.toByteArray()));
    }
}
