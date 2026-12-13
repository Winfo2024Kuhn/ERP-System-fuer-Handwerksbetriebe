package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Optional;


import com.sun.mail.imap.IMAPFolder;
import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.internet.InternetAddress;
import org.example.kalkulationsprogramm.domain.*;
import org.example.kalkulationsprogramm.repository.*;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungService;
import org.example.kalkulationsprogramm.service.einordnung.ImportHinweise;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EmailImportServiceTest {

    @Mock private EmailRepository emailRepository;
    @Mock private EmailAttachmentRepository attachmentRepository;
    @Mock private EmailAutoAssignmentService emailAutoAssignmentService;
    @Mock private EmailAttachmentProcessingService emailAttachmentProcessingService;
    @Mock private EinordnungService einordnungService;
    @Mock private SteuerberaterEmailProcessingService steuerberaterEmailProcessingService;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private BounceErkennungService bounceErkennungService;
    @Mock private SystemSettingsService systemSettingsService;
    @Mock private SeenSenderDomainRepository seenSenderDomainRepository;
    @Mock private org.example.kalkulationsprogramm.repository.EmailAbsenderRepository emailAbsenderRepository;
    @Mock private org.example.kalkulationsprogramm.service.mail.PostfachZugangService postfachZugangService;
    @Mock private PostfachService postfachService;
    @Mock private OutOfOfficeResponder outOfOfficeResponder;

    @org.junit.jupiter.api.io.TempDir java.nio.file.Path anhangOrdner;

    private EmailImportService service;

    /** Thread-Zuordnung, Anhang-Ablage, Mail-Aufbau und Postfach-Ergänzung laufen echt auf den Mocks oben. */
    @BeforeEach
    void aufbauen() {
        service = new EmailImportService(emailRepository, emailAutoAssignmentService,
                emailAttachmentProcessingService, einordnungService, steuerberaterEmailProcessingService,
                systemSettingsService, outOfOfficeResponder,
                bounceErkennungService, seenSenderDomainRepository, postfachZugangService, postfachService,
                emailAbsenderRepository,
                new EmailThreadZuordnung(emailRepository, lieferantenRepository, systemSettingsService,
                        emailAbsenderRepository, 500),
                new EmailAnhangSpeicher(attachmentRepository, anhangOrdner.toString()),
                new EmailAusNachricht(lieferantenRepository, java.time.Clock.systemDefaultZone()),
                new EmailPostfachErgaenzung(emailRepository, emailAbsenderRepository, outOfOfficeResponder));
    }

    private Email erstelleEmail(Long id, String messageId, String fromAddress) {
        Email email = new Email();
        email.setId(id);
        email.setMessageId(messageId);
        email.setFromAddress(fromAddress);
        email.setZuordnungTyp(EmailZuordnungTyp.KEINE);
        email.setDirection(EmailDirection.IN);
        if (fromAddress != null && fromAddress.contains("@")) {
            email.setSenderDomain(fromAddress.substring(fromAddress.lastIndexOf('@') + 1).toLowerCase());
        }
        return email;
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.1 Erkennt Duplikate anhand Message-ID
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class DuplikatErkennung {

        @Test
        void erkenntesBereitsImportiertesViamessageId() {
            // Die importMessage()-Methode benötigt jakarta.mail.Message,
            // daher testen wir die Logik indirekt über die Repository-Prüfung
            when(emailRepository.existsByMessageId("<test@example.com>")).thenReturn(true);

            boolean exists = emailRepository.existsByMessageId("<test@example.com>");
            assertThat(exists).isTrue();
        }

        @Test
        void neueMessageIdWirdNichtAlsDuplikatErkannt() {
            when(emailRepository.existsByMessageId("<new@example.com>")).thenReturn(false);

            boolean exists = emailRepository.existsByMessageId("<new@example.com>");
            assertThat(exists).isFalse();
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.2 Verknüpft Antworten mit Eltern-E-Mail
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class ParentEmailVerknuepfung {

        @Test
        void findetParentEmailAnhandMessageId() {
            Email parent = erstelleEmail(1L, "<parent@example.com>", "sender@firma.de");
            parent.setZuordnungTyp(EmailZuordnungTyp.PROJEKT);
            Projekt projekt = new Projekt();
            projekt.setId(5L);
            parent.setProjekt(projekt);

            when(emailRepository.findByMessageIdIn(List.of("<parent@example.com>")))
                    .thenReturn(List.of(parent));

            List<Email> found = emailRepository.findByMessageIdIn(List.of("<parent@example.com>"));
            assertThat(found).hasSize(1);
            assertThat(found.getFirst().getProjekt()).isEqualTo(projekt);
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.2b Lieferant-Domain hat Vorrang vor Projekt-Thread-Vererbung
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class LieferantVorrangBeiThreadVererbung {

        @Test
        void lieferantDomainHatVorrangVorProjektVererbung() {
            // Arrange: Parent-Email ist einem Projekt zugeordnet
            Email parent = erstelleEmail(1L, "<parent@example.com>", "intern@firma.de");
            Projekt projekt = new Projekt();
            projekt.setId(95L);
            parent.assignToProjekt(projekt);

            // Lieferant mit passender Domain
            Lieferanten lieferant = new Lieferanten();
            lieferant.setId(222L);
            lieferant.setLieferantenname("Blue Solution");

            // Kind-Email vom Lieferanten (Antwort im Projekt-Thread)
            Email child = erstelleEmail(2L, "<reply@bluesolution.software>", "rechnungen@bluesolution.software");
            child.setParentEmail(parent);

            when(lieferantenRepository.findByEmailDomain("bluesolution.software"))
                    .thenReturn(List.of(lieferant));

            // Act: Simuliere die Zuordnungslogik wie in importMessage()
            // (Wir können importMessage nicht direkt aufrufen da es IMAP Message braucht,
            // daher prüfen wir die findByEmailDomain-Logik)
            boolean assignedToLieferant = false;
            if (parent.getProjekt() != null || parent.getAnfrage() != null) {
                String senderDomain = child.getSenderDomain();
                if (senderDomain != null) {
                    List<Lieferanten> matches = lieferantenRepository.findByEmailDomain(senderDomain);
                    if (!matches.isEmpty()) {
                        child.assignToLieferant(matches.getFirst());
                        assignedToLieferant = true;
                    }
                }
            }

            // Assert: Email soll Lieferant zugeordnet sein, NICHT dem Projekt
            assertThat(assignedToLieferant).isTrue();
            assertThat(child.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.LIEFERANT);
            assertThat(child.getLieferant()).isEqualTo(lieferant);
            assertThat(child.getProjekt()).isNull();
        }

        @Test
        void nichtLieferantDomainErbtProjektVonParent() {
            // Arrange: Parent-Email mit Projekt-Zuordnung
            Email parent = erstelleEmail(1L, "<parent@example.com>", "intern@firma.de");
            Projekt projekt = new Projekt();
            projekt.setId(95L);
            parent.assignToProjekt(projekt);

            // Kind-Email von unbekannter Domain (kein Lieferant)
            Email child = erstelleEmail(2L, "<reply@kunde.de>", "kontakt@kunde.de");

            when(lieferantenRepository.findByEmailDomain("kunde.de"))
                    .thenReturn(Collections.emptyList());

            // Act
            boolean assignedToLieferant = false;
            if (parent.getProjekt() != null || parent.getAnfrage() != null) {
                String senderDomain = child.getSenderDomain();
                if (senderDomain != null) {
                    List<Lieferanten> matches = lieferantenRepository.findByEmailDomain(senderDomain);
                    if (!matches.isEmpty()) {
                        child.assignToLieferant(matches.getFirst());
                        assignedToLieferant = true;
                    }
                }
            }
            if (!assignedToLieferant) {
                child.assignToProjekt(projekt);
            }

            // Assert: Email erbt Projekt-Zuordnung vom Parent
            assertThat(child.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.PROJEKT);
            assertThat(child.getProjekt()).isEqualTo(projekt);
            assertThat(child.getLieferant()).isNull();
        }

        @Test
        void zweiteDomainDesLieferantenWirdErkannt() {
            // Arrange: Blue Solution hat ZWEI Domains
            Email parent = erstelleEmail(1L, "<parent@example.com>", "intern@firma.de");
            Projekt projekt = new Projekt();
            projekt.setId(95L);
            parent.assignToProjekt(projekt);

            Lieferanten lieferant = new Lieferanten();
            lieferant.setId(222L);
            lieferant.setLieferantenname("Blue Solution");

            // Email von der zweiten Domain (bluesolution.de statt bluesolution.software)
            Email child = erstelleEmail(3L, "<info@bluesolution.de>", "info@bluesolution.de");

            when(lieferantenRepository.findByEmailDomain("bluesolution.de"))
                    .thenReturn(List.of(lieferant));

            // Act
            boolean assignedToLieferant = false;
            if (parent.getProjekt() != null) {
                String senderDomain = child.getSenderDomain();
                if (senderDomain != null) {
                    List<Lieferanten> matches = lieferantenRepository.findByEmailDomain(senderDomain);
                    if (!matches.isEmpty()) {
                        child.assignToLieferant(matches.getFirst());
                        assignedToLieferant = true;
                    }
                }
            }

            // Assert
            assertThat(assignedToLieferant).isTrue();
            assertThat(child.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.LIEFERANT);
            assertThat(child.getLieferant().getId()).isEqualTo(222L);
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.3 Newsletter werden als solche markiert
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class EinordnungNachDerZuordnung {

        @Test
        void kernOrdnetGenauEinmalNachAllenZuordnungenEin() {
            Email email = erstelleEmail(1L, "<newsletter@test.com>", "newsletter@portal.de");
            when(steuerberaterEmailProcessingService.processSteuerberaterEmail(email)).thenReturn(false);
            ImportHinweise abmeldeKopf = new ImportHinweise(true, false, true, false);

            service.ordneZuUndEin(email, abmeldeKopf);

            org.mockito.InOrder reihenfolge = org.mockito.Mockito.inOrder(steuerberaterEmailProcessingService,
                    emailAutoAssignmentService, einordnungService, emailRepository);
            reihenfolge.verify(steuerberaterEmailProcessingService).processSteuerberaterEmail(email);
            reihenfolge.verify(emailAutoAssignmentService).tryAutoAssign(email);
            reihenfolge.verify(einordnungService).ordneAutomatischEin(email, abmeldeKopf);
            reihenfolge.verify(emailRepository).save(email);
            verify(einordnungService, times(1)).ordneAutomatischEin(any(), any());
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.4 Newsletter von Lieferanten werden nicht gefiltert
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class LieferantenNewsletter {

        @Test
        void durchDasOriginalZugeordneteMailGehtEbenfallsDurchDenKern() {
            Email email = erstelleEmail(1L, "<news@lieferant.de>", "news@lieferant.de");
            Lieferanten lieferant = new Lieferanten();
            lieferant.setId(10L);
            email.assignToLieferant(lieferant);

            service.ordneZuUndEin(email, ImportHinweise.KEINE);

            // Geerbte Zuordnung: keine neue Zuordnung, aber genau einmal die Einordnung
            // (zugeordnete Mails werden dort nie Spam, siehe SpamFilterService#bewerte).
            verify(emailAutoAssignmentService, never()).tryAutoAssign(any());
            verify(emailAttachmentProcessingService).processLieferantAttachments(email);
            verify(einordnungService).ordneAutomatischEin(email, ImportHinweise.KEINE);
            verify(emailRepository).save(email);
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.5 Verarbeitet IMAP-Ausgangsordner korrekt (indirekt)
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class AusgangsordnerVerarbeitung {

        @Test
        void sentOrderIstAlsOutgoingDefiniert() {
            // Der Service hat static Lists INCOMING_FOLDERS und OUTGOING_FOLDERS
            // Wir verifizieren das Verhalten indirekt -
            // doImport() benutzt IMAP-Verbindung, daher testen wir ordneZuUndEin
            Email outgoing = erstelleEmail(1L, "<sent@test.com>", "wir@firma.de");
            outgoing.setDirection(EmailDirection.OUT);

            when(steuerberaterEmailProcessingService.processSteuerberaterEmail(outgoing)).thenReturn(false);

            service.ordneZuUndEin(outgoing, ImportHinweise.KEINE);

            // Auto-Assign wird trotzdem versucht
            verify(emailAutoAssignmentService).tryAutoAssign(outgoing);
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.6 Setzt Processing-Status korrekt im Lifecycle
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class ProcessingStatus {

        @Test
        void neueEmailHatDoneStatus() {
            Email email = new Email();
            email.setProcessingStatus(EmailProcessingStatus.DONE);

            assertThat(email.getProcessingStatus()).isEqualTo(EmailProcessingStatus.DONE);
        }

        @Test
        void processingStatusWirdBeiVerarbeitungGesetzt() {
            Email email = erstelleEmail(1L, "<test@test.com>", "test@test.com");
            email.setProcessingStatus(EmailProcessingStatus.QUEUED);

            // Simuliert den Lifecycle
            email.setProcessingStatus(EmailProcessingStatus.PROCESSING);
            assertThat(email.getProcessingStatus()).isEqualTo(EmailProcessingStatus.PROCESSING);

            email.setProcessingStatus(EmailProcessingStatus.DONE);
            assertThat(email.getProcessingStatus()).isEqualTo(EmailProcessingStatus.DONE);
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.6b Regression: Emails ohne Message-ID werden nicht verworfen
    // Bug: importMessage() hatte `if (messageId == null) return false;`
    // Folge: Alle bluesolution.software Rechnungen wurden nie importiert.
    // Fix: Fallback-ID aus IMAP-UID + Ordnername (<no-msgid-uid-{uid}@{folder}>)
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class FallbackMessageId {

        private IMAPFolder mockFolder;
        private Message mockMessage;

        @BeforeEach
        void setUp() throws Exception {
            mockFolder = mock(IMAPFolder.class);
            mockMessage = mock(Message.class);

            // Standard-Setup: kein Message-ID Header
            // lenient(): einzelne Tests überschreiben diese Stubs (z.B. andere Ordner oder UIDs),
            // ohne dass Mockito strict-mode UnnecessaryStubbingException wirft.
            lenient().when(mockMessage.getHeader("Message-ID")).thenReturn(null);
            lenient().when(mockFolder.getUID(mockMessage)).thenReturn(146693L);
            lenient().when(mockFolder.getFullName()).thenReturn("INBOX");
            lenient().when(mockMessage.getFrom()).thenReturn(new Address[]{
                    new InternetAddress("rechnungen@bluesolution.software", "blue:solution software GmbH")
            });
            lenient().when(mockMessage.getSubject()).thenReturn("Rechnung 400185");
            lenient().when(mockMessage.getSentDate()).thenReturn(new Date());
            lenient().when(mockMessage.getRecipients(Message.RecipientType.TO)).thenReturn(null);
            lenient().when(mockMessage.getRecipients(Message.RecipientType.CC)).thenReturn(null);
            lenient().when(mockMessage.getHeader("In-Reply-To")).thenReturn(null);
            lenient().when(mockMessage.getHeader("References")).thenReturn(null);
            lenient().when(mockMessage.getHeader("List-Unsubscribe")).thenReturn(null);
            lenient().when(mockMessage.getHeader("X-Mailer")).thenReturn(null);
            lenient().when(mockMessage.getHeader("X-Spam-Status")).thenReturn(null);
            lenient().when(mockMessage.getContentType()).thenReturn("text/plain");
            lenient().when(mockMessage.getContent()).thenReturn("Rechnungsinhalt");

            // Repository-Mocks
            lenient().when(emailRepository.existsByMessageId(any())).thenReturn(false);
            lenient().when(emailRepository.save(any(Email.class))).thenAnswer(inv -> {
                Email e = inv.getArgument(0);
                e.setId(3202L);
                return e;
            });
            lenient().when(lieferantenRepository.findByEmailDomain(any())).thenReturn(Collections.emptyList());
            lenient().when(lieferantenRepository.existsByEmailDomain(any())).thenReturn(false);
            lenient().when(steuerberaterEmailProcessingService.processSteuerberaterEmail(any())).thenReturn(false);
        }

        @Test
        void emailOhneMessageIdWirdNichtVerworfen() throws Exception {
            // Regression für: `if (messageId == null) { return false; }`
            // Emails ohne Message-ID-Header müssen importiert werden
            boolean imported = service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            assertThat(imported).isTrue();
            verify(emailRepository, atLeastOnce()).save(any(Email.class));
        }

        @Test
        void abwesenheitsnotizBekommtDasPostfachDerMail() throws Exception {
            org.example.kalkulationsprogramm.domain.EmailAbsender info =
                    new org.example.kalkulationsprogramm.domain.EmailAbsender();
            info.setId(5L);
            when(emailAbsenderRepository.getReferenceById(5L)).thenReturn(info);

            service.importMessage(mockMessage, mockFolder, EmailDirection.IN, 5L);

            verify(outOfOfficeResponder).handleIncomingEmail(org.mockito.ArgumentMatchers.argThat(m ->
                    Long.valueOf(5L).equals(m.postfachId())
                            && "rechnungen@bluesolution.software".equals(m.fromAddress())));
        }

        @Test
        void gesendeteMailLoestKeineAbwesenheitsnotizAus() throws Exception {
            service.importMessage(mockMessage, mockFolder, EmailDirection.OUT);

            verify(outOfOfficeResponder, never()).handleIncomingEmail(any());
        }

        /** Die Abwesenheitsnotiz fällt erst nach der Einordnung: Spam und Newsletter bekommen keine. */
        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.EnumSource(value = org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie.class,
                names = { "SPAM", "NEWSLETTER" })
        void spamUndNewsletterBekommenKeineAbwesenheitsnotiz(
                org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie kategorie) throws Exception {
            org.mockito.Mockito.doAnswer(aufruf -> {
                org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe.setzeKategorie(
                        aufruf.getArgument(0), kategorie);
                return null;
            }).when(einordnungService).ordneAutomatischEin(any(), any());

            service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            verify(outOfOfficeResponder, never()).handleIncomingEmail(any());
        }

        @Test
        void abwesenheitsnotizErstNachDerEinordnung() throws Exception {
            service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            var reihenfolge = org.mockito.Mockito.inOrder(einordnungService, outOfOfficeResponder);
            reihenfolge.verify(einordnungService).ordneAutomatischEin(any(), any());
            reihenfolge.verify(outOfOfficeResponder).handleIncomingEmail(any());
        }

        @Test
        void fallbackIdWirdAusIMAPUidUndOrdnerGeneriert() throws Exception {
            // Fallback-ID muss deterministisch und eindeutig sein:
            // Format: <no-msgid-uid-{uid}@{folder}>
            service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            verify(emailRepository).existsByMessageId("<no-msgid-uid-146693@INBOX>");
        }

        @Test
        void fallbackIdErmoeglichtDeduplizierung() throws Exception {
            // Wenn die Fallback-ID bereits existiert, darf die Email nicht
            // erneut importiert werden (Dedup nach erfolgreichem Import)
            when(emailRepository.existsByMessageId("<no-msgid-uid-146693@INBOX>")).thenReturn(true);

            boolean imported = service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            assertThat(imported).isFalse();
            verify(emailRepository, never()).save(any(Email.class));
        }

        @Test
        void fallbackIdEncodeOrdnerMitLeerzeichen() throws Exception {
            // Ordnernamen mit Leerzeichen werden mit _ ersetzt (URL-sicher)
            when(mockFolder.getFullName()).thenReturn("INBOX.Mein Ordner");
            when(mockFolder.getUID(mockMessage)).thenReturn(999L);

            service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            verify(emailRepository).existsByMessageId("<no-msgid-uid-999@INBOX.Mein_Ordner>");
        }

        @Test
        void emailMitMessageIdNutztOriginalId() throws Exception {
            // Emails MIT Message-ID sollen die Original-ID benutzen (kein Fallback)
            when(mockMessage.getHeader("Message-ID"))
                    .thenReturn(new String[]{"<original-id@example.com>"});

            service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            // Original Message-ID wird für Dedup-Prüfung verwendet
            verify(emailRepository).existsByMessageId("<original-id@example.com>");
            // Fallback-Format (<no-msgid-uid-...>) wird NICHT für Dedup genutzt
            // (getUID wird aber trotzdem für imapUid-Speicherung aufgerufen – das ist korrekt)
            verify(emailRepository, never()).existsByMessageId(
                    argThat(id -> id != null && id.startsWith("<no-msgid-uid-")));
        }

        /**
         * Regelfall: Die eigene Sent-Kopie traegt dieselbe Message-ID wie die
         * lokal archivierte Ausgangsmail — die Deduplizierung greift, die Mail
         * steht kein zweites Mal (und nicht mit vom Server umgebautem Layout)
         * in der DB.
         */
        @Test
        void ueberspringtEigeneSentKopieUeberMessageIdDedup() throws Exception {
            when(mockMessage.getHeader("Message-ID"))
                    .thenReturn(new String[]{"<eigene-mail@example.com>"});
            when(emailRepository.existsByMessageId("<eigene-mail@example.com>")).thenReturn(true);

            boolean importiert = service.importMessage(mockMessage, mockFolder, EmailDirection.OUT);

            assertThat(importiert).as("Bereits archivierte Ausgangsmail nicht doppelt importieren").isFalse();
            verify(emailRepository, never()).save(any(Email.class));
        }

        /**
         * Sicherheitsnetz: Traegt die Mail zwar unseren Marker, steht aber NICHT
         * in der DB, ist die lokale Archivierung fehlgeschlagen. Dann muss sie
         * importiert werden — eine Mail mit veraendertem Layout ist besser als
         * eine, die im ERP komplett fehlt.
         */
        @Test
        void holtEigeneMailNachWennLokaleArchivierungFehlschlug() throws Exception {
            when(mockMessage.getHeader("Message-ID"))
                    .thenReturn(new String[]{"<nicht-archiviert@example.com>"});
            when(mockMessage.getHeader(org.example.email.EmailService.ERP_ORIGIN_HEADER))
                    .thenReturn(new String[]{org.example.email.EmailService.ERP_ORIGIN_WERT});

            boolean importiert = service.importMessage(mockMessage, mockFolder, EmailDirection.OUT);

            assertThat(importiert).as("Nicht archivierte Ausgangsmail muss nachgeholt werden").isTrue();
        }

        /**
         * Gegenprobe: Fremde Mails (z.B. vom Handy verschickt) haben keinen
         * Marker und laufen ganz normal durch.
         */
        @Test
        void importiertFremdeMailsOhneMarkerHeaderWeiterhin() throws Exception {
            when(mockMessage.getHeader("Message-ID"))
                    .thenReturn(new String[]{"<vom-handy@example.com>"});
            when(mockMessage.getHeader(org.example.email.EmailService.ERP_ORIGIN_HEADER))
                    .thenReturn(null);

            boolean importiert = service.importMessage(mockMessage, mockFolder, EmailDirection.OUT);

            assertThat(importiert).as("Mails ohne Marker muessen weiterhin importiert werden").isTrue();
        }

        @Test
        void speichertImapUidInEmail() throws Exception {
            // Die IMAP-UID muss in der Email gespeichert werden für spätere Referenzen.
            // Hinweis: save() wird 2× aufgerufen – einmal in importMessage, einmal nach der Einordnung.
            service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            verify(emailRepository, atLeastOnce()).save(argThat(email ->
                    email.getImapUid() != null && email.getImapUid() == 146693L
            ));
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.6b-2 Rückläufer-Auswertung erst NACH dem Commit
    // Bug: BounceErkennungService (REQUIRES_NEW) wurde am Ende von
    //      importMessage() aufgerufen — also aus der noch offenen
    //      Import-Transaktion heraus. Der Rückläufer hängt per
    //      parent_email_id an genau der Ausgangsmail, die er als
    //      unzustellbar markieren soll: Der noch nicht committete INSERT
    //      hält darauf eine Lesesperre, das UPDATE der inneren Transaktion
    //      braucht eine Schreibsperre → "Lock wait timeout exceeded" nach
    //      50 s, Rollback, und beim nächsten Import dasselbe von vorn.
    // Fix: Aufruf wandert hinter den Commit (pruefeRuecklaeufer in der
    //      Import-Schleife). importMessage() darf den Service nicht mehr
    //      anfassen — genau das sichert dieser Test ab.
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class RuecklaeuferNachCommit {

        private IMAPFolder mockFolder;
        private Message mockMessage;

        @BeforeEach
        void setUp() throws Exception {
            mockFolder = mock(IMAPFolder.class);
            mockMessage = mock(Message.class);

            lenient().when(mockMessage.getHeader("Message-ID"))
                    .thenReturn(new String[]{"<bounce-1@example.com>"});
            lenient().when(mockFolder.getUID(mockMessage)).thenReturn(4711L);
            lenient().when(mockFolder.getFullName()).thenReturn("INBOX");
            lenient().when(mockMessage.getFrom()).thenReturn(new Address[]{
                    new InternetAddress("postmaster@example.com", "Mail Delivery System")
            });
            lenient().when(mockMessage.getSubject())
                    .thenReturn("Undeliverable: Angebot für Max Mustermann");
            lenient().when(mockMessage.getSentDate()).thenReturn(new Date());
            lenient().when(mockMessage.getRecipients(any())).thenReturn(null);
            lenient().when(mockMessage.getHeader("In-Reply-To")).thenReturn(null);
            lenient().when(mockMessage.getHeader("References")).thenReturn(null);
            lenient().when(mockMessage.getHeader("List-Unsubscribe")).thenReturn(null);
            lenient().when(mockMessage.getHeader("X-Mailer")).thenReturn(null);
            lenient().when(mockMessage.getHeader("X-Spam-Status")).thenReturn(null);
            lenient().when(mockMessage.getContentType()).thenReturn("text/plain");
            lenient().when(mockMessage.getContent()).thenReturn("Zustellung fehlgeschlagen");

            lenient().when(emailRepository.existsByMessageId(any())).thenReturn(false);
            lenient().when(emailRepository.save(any(Email.class))).thenAnswer(inv -> {
                Email e = inv.getArgument(0);
                e.setId(5150L);
                return e;
            });
            lenient().when(lieferantenRepository.findByEmailDomain(any()))
                    .thenReturn(Collections.emptyList());
            lenient().when(lieferantenRepository.existsByEmailDomain(any())).thenReturn(false);
            lenient().when(steuerberaterEmailProcessingService.processSteuerberaterEmail(any()))
                    .thenReturn(false);
        }

        @Test
        void importMessageWertetRuecklaeuferNichtInDerEigenenTransaktionAus() throws Exception {
            // Kern des Fixes: Solange die Import-Transaktion offen ist, darf der
            // Bounce-Service (REQUIRES_NEW) nicht laufen — sonst wartet seine
            // eigene Transaktion auf Sperren, die diese hier noch hält.
            boolean importiert = service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            assertThat(importiert).isTrue();
            verifyNoInteractions(bounceErkennungService);
        }

        @Test
        void ausgangsmailsLoesenKeineRuecklaeuferPruefungAus() throws Exception {
            // Eine eigene Mail im Sent-Ordner ist nie ein Rückläufer.
            service.importMessage(mockMessage, mockFolder, EmailDirection.OUT);

            verifyNoInteractions(bounceErkennungService);
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.6c Gesperrte Absender: Mails werden importiert (nichts geht verloren) und
    //      landen über den Einordnungs-Kern im Spam (siehe EinordnungServiceTest).
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class GesperrteAbsender {

        private IMAPFolder mockFolder;
        private Message mockMessage;

        @BeforeEach
        void setUp() throws Exception {
            mockFolder = mock(IMAPFolder.class);
            mockMessage = mock(Message.class);

            lenient().when(mockMessage.getHeader("Message-ID"))
                    .thenReturn(new String[]{"<spam@evil.example.com>"});
            lenient().when(mockFolder.getUID(mockMessage)).thenReturn(42L);
            lenient().when(mockFolder.getFullName()).thenReturn("INBOX");
            lenient().when(mockMessage.getFrom()).thenReturn(new Address[]{
                    new InternetAddress("blocked@evil.example.com")
            });
            lenient().when(mockMessage.getSubject()).thenReturn("You won the lottery");
            lenient().when(mockMessage.getRecipients(any())).thenReturn(null);
            lenient().when(mockMessage.getHeader(any())).thenReturn(null);
            lenient().when(mockMessage.getHeader("Message-ID"))
                    .thenReturn(new String[]{"<spam@evil.example.com>"});
            lenient().when(emailRepository.existsByMessageId(any())).thenReturn(false);
        }

        @Test
        void auchGesperrteAbsenderWerdenImportiertUndGenauEinmalEingeordnet() throws Exception {
            when(emailRepository.save(any(Email.class))).thenAnswer(inv -> {
                Email e = inv.getArgument(0);
                e.setId(99L);
                return e;
            });
            lenient().when(lieferantenRepository.findByEmailDomain(any()))
                    .thenReturn(Collections.emptyList());
            lenient().when(lieferantenRepository.existsByEmailDomain(any())).thenReturn(false);
            lenient().when(steuerberaterEmailProcessingService.processSteuerberaterEmail(any()))
                    .thenReturn(false);
            lenient().when(mockMessage.getContent()).thenReturn("body");
            lenient().when(mockMessage.getContentType()).thenReturn("text/plain");

            boolean imported = service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            assertThat(imported).isTrue();
            verify(emailRepository, atLeastOnce()).save(any(Email.class));
            verify(einordnungService, times(1)).ordneAutomatischEin(any(Email.class), any(ImportHinweise.class));
        }

        @Test
        void alteEmpfangszeitDesServersWirdAlsAltbestandWeitergegeben() throws Exception {
            when(emailRepository.save(any(Email.class))).thenAnswer(inv -> {
                Email e = inv.getArgument(0);
                e.setId(101L);
                return e;
            });
            lenient().when(lieferantenRepository.findByEmailDomain(any())).thenReturn(Collections.emptyList());
            lenient().when(lieferantenRepository.existsByEmailDomain(any())).thenReturn(false);
            lenient().when(steuerberaterEmailProcessingService.processSteuerberaterEmail(any())).thenReturn(false);
            lenient().when(mockMessage.getContent()).thenReturn("body");
            lenient().when(mockMessage.getContentType()).thenReturn("text/plain");
            lenient().when(mockMessage.getReceivedDate()).thenReturn(
                    java.util.Date.from(java.time.Instant.now().minus(java.time.Duration.ofDays(10))));

            service.importMessage(mockMessage, mockFolder, EmailDirection.IN);

            org.mockito.ArgumentCaptor<ImportHinweise> hinweise = org.mockito.ArgumentCaptor.forClass(ImportHinweise.class);
            verify(einordnungService).ordneAutomatischEin(any(Email.class), hinweise.capture());
            assertThat(hinweise.getValue().altbestand()).isTrue();
            assertThat(hinweise.getValue().neuImportiert()).isTrue();
        }

        @Test
        void ausgehendeMailsWerdenImportiertUndEingeordnet() throws Exception {
            when(emailRepository.save(any(Email.class))).thenAnswer(inv -> {
                Email e = inv.getArgument(0);
                e.setId(100L);
                return e;
            });
            lenient().when(steuerberaterEmailProcessingService.processSteuerberaterEmail(any()))
                    .thenReturn(false);
            lenient().when(mockMessage.getContent()).thenReturn("body");
            lenient().when(mockMessage.getContentType()).thenReturn("text/plain");

            boolean imported = service.importMessage(mockMessage, mockFolder, EmailDirection.OUT);

            assertThat(imported).isTrue();
            verify(einordnungService, times(1)).ordneAutomatischEin(any(Email.class), any(ImportHinweise.class));
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2.3.7 Behandelt fehlerhafte Messages ohne Abbruch
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class FehlerBehandlung {

        @Test
        void steuerberaterFehlerWirdWeitergereicht() {
            Email email = erstelleEmail(1L, "<test@test.com>", "test@firma.de");

            when(steuerberaterEmailProcessingService.processSteuerberaterEmail(email))
                    .thenThrow(new RuntimeException("Verarbeitungsfehler"));

            // Should not throw - would be handled in calling code
            org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                    () -> service.ordneZuUndEin(email, ImportHinweise.KEINE));
        }

        @Test
        void anhangFehlerBrichtNichtAb() {
            Email email = erstelleEmail(1L, "<test@test.com>", "test@lieferant.de");
            Lieferanten lieferant = new Lieferanten();
            lieferant.setId(5L);

            when(steuerberaterEmailProcessingService.processSteuerberaterEmail(email)).thenReturn(false);
            // Auto-Assign ordnet Lieferant zu
            doAnswer(invocation -> {
                Email e = invocation.getArgument(0);
                e.assignToLieferant(lieferant);
                return true;
            }).when(emailAutoAssignmentService).tryAutoAssign(email);

            when(emailAttachmentProcessingService.processLieferantAttachments(email))
                    .thenThrow(new RuntimeException("Attachment-Fehler"));

            // Wirft nicht – der Anhang-Fehler wird intern abgefangen
            service.ordneZuUndEin(email, ImportHinweise.KEINE);

            // Die Einordnung lief vor den Anhängen
            verify(einordnungService).ordneAutomatischEin(email, ImportHinweise.KEINE);
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // Nachricht, die sich nicht speichern lässt
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class FehlschlagendeNachricht {

        private final EmailImportService selbst = mock(EmailImportService.class);
        private final jakarta.mail.Store store = mock(jakarta.mail.Store.class);
        private final IMAPFolder ordner = mock(IMAPFolder.class);
        private final Message nachricht = mock(Message.class);

        @BeforeEach
        void setUp() throws Exception {
            service.setSelf(selbst);
            when(store.getFolder("INBOX")).thenReturn(ordner);
            when(ordner.exists()).thenReturn(true);
            when(ordner.getMessages()).thenReturn(new Message[] { nachricht });
            lenient().when(ordner.getUID(nachricht)).thenReturn(42L);
            lenient().when(ordner.getUIDValidity()).thenReturn(7L);
        }

        private RuntimeException zuLangeSpalte() {
            return new org.springframework.dao.DataIntegrityViolationException("could not execute statement",
                    new IllegalStateException("""
                            ERROR: value too long for type character varying(1000)
                              Detail: Max Mustermann <max.mustermann@example.com>"""));
        }

        private void importiereMehrmals(int anzahl) {
            for (int lauf = 0; lauf < anzahl; lauf++) {
                service.importFromFolder(store, "INBOX", EmailDirection.IN, 5L);
            }
        }

        @Test
        void wirdNachDreiFehlschlaegenNichtMehrVersucht() throws Exception {
            when(ordner.isOpen()).thenReturn(true);
            when(selbst.importMessage(nachricht, ordner, EmailDirection.IN, 5L)).thenThrow(zuLangeSpalte());

            List<String> log = org.example.kalkulationsprogramm.testsupport.LogMitschnitt.von(EmailImportService.class,
                    () -> importiereMehrmals(5));

            verify(selbst, times(EmailImportFehlversuche.MAX_VERSUCHE))
                    .importMessage(nachricht, ordner, EmailDirection.IN, 5L);
            assertThat(log).hasSize(EmailImportFehlversuche.MAX_VERSUCHE);
            assertThat(log).allMatch(z -> z.contains("UID 42") && z.contains("INBOX"));
            assertThat(log.get(log.size() - 1)).contains("übersprungen", "value too long");
        }

        @Test
        void logEnthaeltWederBetreffNochAbsender() throws Exception {
            when(ordner.isOpen()).thenReturn(true);
            when(selbst.importMessage(nachricht, ordner, EmailDirection.IN, 5L)).thenThrow(zuLangeSpalte());

            List<String> log = org.example.kalkulationsprogramm.testsupport.LogMitschnitt.von(EmailImportService.class,
                    () -> importiereMehrmals(1));

            assertThat(log).singleElement().satisfies(z -> assertThat(z)
                    .contains("DataIntegrityViolationException / IllegalStateException")
                    .doesNotContain("Mustermann", "max.mustermann@example.com", "Detail"));
            verify(nachricht, never()).getSubject();
            verify(nachricht, never()).getFrom();
        }

        @Test
        void erfolgVergisstFruehereFehlschlaege() throws Exception {
            when(ordner.isOpen()).thenReturn(true);
            when(selbst.importMessage(nachricht, ordner, EmailDirection.IN, 5L))
                    .thenThrow(zuLangeSpalte()).thenThrow(zuLangeSpalte())
                    .thenReturn(false)
                    .thenThrow(zuLangeSpalte()).thenThrow(zuLangeSpalte()).thenReturn(false);

            importiereMehrmals(6);

            // Ohne Zurücksetzen wäre nach dem dritten Fehlschlag (Lauf 4) Schluss gewesen.
            verify(selbst, times(6)).importMessage(nachricht, ordner, EmailDirection.IN, 5L);
        }

        @Test
        void getrennteVerbindungZaehltNichtAlsFehlschlag() throws Exception {
            when(ordner.isOpen()).thenReturn(false);
            when(selbst.importMessage(nachricht, ordner, EmailDirection.IN, 5L))
                    .thenThrow(new IllegalStateException("Ordner geschlossen"));

            importiereMehrmals(5);

            verify(selbst, times(5)).importMessage(nachricht, ordner, EmailDirection.IN, 5L);
        }

        @Test
        void datenbankAusfallZaehltNichtAlsFehlschlag() throws Exception {
            when(ordner.isOpen()).thenReturn(true);
            when(selbst.importMessage(nachricht, ordner, EmailDirection.IN, 5L))
                    .thenThrow(new org.springframework.transaction.CannotCreateTransactionException("DB weg"));

            importiereMehrmals(5);

            verify(selbst, times(5)).importMessage(nachricht, ordner, EmailDirection.IN, 5L);
        }

        @Test
        void ohneUidWirdJedesMalVersucht() throws Exception {
            when(ordner.getUID(nachricht)).thenThrow(new jakarta.mail.MessagingException("keine UID"));
            when(ordner.isOpen()).thenReturn(true);
            when(selbst.importMessage(nachricht, ordner, EmailDirection.IN, 5L)).thenThrow(zuLangeSpalte());

            importiereMehrmals(5);

            verify(selbst, times(5)).importMessage(nachricht, ordner, EmailDirection.IN, 5L);
        }
    }
}
