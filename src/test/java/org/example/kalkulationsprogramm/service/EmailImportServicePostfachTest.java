package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.service.mail.PostfachZugang;
import org.example.kalkulationsprogramm.service.mail.PostfachZugangService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sun.mail.imap.IMAPFolder;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;

/** Abruf über mehrere Postfächer: Schleife, Status, Dedupe. Ohne echten Mail-Server. */
@ExtendWith(MockitoExtension.class)
class EmailImportServicePostfachTest {

    @Mock private EmailRepository emailRepository;
    @Mock private SystemSettingsService systemSettingsService;
    @Mock private PostfachZugangService postfachZugangService;
    @Mock private PostfachService postfachService;
    @Mock private EmailAbsenderRepository emailAbsenderRepository;
    @Mock private OutOfOfficeResponder outOfOfficeResponder;

    private EmailImportService service;

    /** Port 1 auf localhost: Verbindung wird sofort abgewiesen, kein Netz nötig. */
    private static PostfachZugang unerreichbar(Long id, boolean haupt) {
        return new PostfachZugang(id, "p" + id + "@example.com", null, "p" + id + "@example.com", "pw",
                "127.0.0.1", 1, "127.0.0.1", 1, haupt);
    }

    /** Die Postfach-Ergänzung läuft echt auf den Mocks oben; was hier nicht gebraucht wird, bleibt leer. */
    @BeforeEach
    void selbst() {
        service = new EmailImportService(emailRepository, null, null, null, null, systemSettingsService,
                outOfOfficeResponder, null, null, postfachZugangService, postfachService, emailAbsenderRepository,
                null, null, null,
                new EmailPostfachErgaenzung(emailRepository, emailAbsenderRepository, outOfOfficeResponder));
        service.setSelf(service);
    }

    @Nested
    class Abruf {

        @Test
        void ohnePostfachUndOhneAltkontoPassiertNichts() {
            when(postfachZugangService.abrufbarePostfaecher()).thenReturn(List.of());
            when(systemSettingsService.isImapConfigured()).thenReturn(false);

            assertThat(service.doImport()).isZero();
            verify(postfachService, never()).merkeAbruf(any(), any());
        }

        @Test
        void ohnePostfachGiltDasAltkonto() {
            when(postfachZugangService.abrufbarePostfaecher()).thenReturn(List.of());
            when(systemSettingsService.isImapConfigured()).thenReturn(true);
            when(systemSettingsService.getStandardImapZugang()).thenReturn(
                    new SystemSettingsService.ImapZugang("imap.example.com", 993, "alt@example.com", "pw"));

            List<PostfachZugang> zugaenge = service.abrufZugaenge();

            assertThat(zugaenge).singleElement().satisfies(z -> {
                assertThat(z.postfachId()).isNull();
                assertThat(z.hauptpostfach()).isTrue();
                assertThat(z.imapHost()).isEqualTo("imap.example.com");
                assertThat(z.benutzername()).isEqualTo("alt@example.com");
            });
        }

        @Test
        void jedesPostfachBekommtSeinenStatusAuchWennEsScheitert() {
            when(postfachZugangService.abrufbarePostfaecher()).thenReturn(List.of(unerreichbar(1L, true), unerreichbar(2L, false)));

            assertThat(service.doImport()).isZero();

            verify(postfachService).merkeAbruf(eq(1L), eq("Server nicht erreichbar – bitte Server und Port prüfen."));
            verify(postfachService).merkeAbruf(eq(2L), eq("Server nicht erreichbar – bitte Server und Port prüfen."));
        }

        @Test
        void unerwarteterFehlerWirdAuchGemerkt() {
            PostfachZugang kaputt = new PostfachZugang(3L, "p3@example.com", null, "p3@example.com", "pw",
                    null, 465, null, 993, false);
            when(postfachZugangService.abrufbarePostfaecher()).thenReturn(List.of(kaputt));

            service.doImport();

            verify(postfachService).merkeAbruf(eq(3L), anyString());
        }

        @Test
        void fehlerTexte() {
            assertThat(ImapAbrufFehler.abrufFehlerText(new AuthenticationFailedException("535")))
                    .startsWith("Anmeldung fehlgeschlagen");
            assertThat(ImapAbrufFehler.abrufFehlerText(new MessagingException("x", new java.net.UnknownHostException("h"))))
                    .startsWith("Server nicht gefunden");
            assertThat(ImapAbrufFehler.abrufFehlerText(new MessagingException("x", new java.net.SocketTimeoutException())))
                    .startsWith("Server nicht erreichbar");
            assertThat(ImapAbrufFehler.abrufFehlerText(new IllegalStateException("?")))
                    .isEqualTo("Abruf fehlgeschlagen – bitte die Verbindung testen.");
        }
    }

    @Nested
    class Dedupe {

        private Message nachricht(String messageId) throws MessagingException {
            Message msg = mock(Message.class);
            when(msg.getHeader("Message-ID")).thenReturn(new String[] { messageId });
            return msg;
        }

        @Test
        void bekannteMailBekommtNurDasZweitePostfach() throws Exception {
            Message msg = nachricht("<doppelt@example.org>");
            IMAPFolder folder = mock(IMAPFolder.class);
            when(folder.getFullName()).thenReturn("INBOX");
            when(folder.getUID(msg)).thenReturn(42L);
            Email vorhanden = new Email();
            vorhanden.setDirection(EmailDirection.IN);
            EmailAbsender max = new EmailAbsender();
            max.setId(5L);
            when(emailRepository.existsByMessageId("<doppelt@example.org>")).thenReturn(true);
            when(emailRepository.findByMessageId("<doppelt@example.org>")).thenReturn(Optional.of(vorhanden));
            when(emailAbsenderRepository.getReferenceById(5L)).thenReturn(max);

            assertThat(service.importMessage(msg, folder, EmailDirection.IN, 5L)).isFalse();

            assertThat(vorhanden.getPostfachZuordnungen()).singleElement()
                    .satisfies(z -> assertThat(z.getImapUid()).isEqualTo(42L));
            verify(emailRepository).save(vorhanden);
        }

        /** Bekannte Eingangsmail taucht in Postfach 5 auf – Ordner-Richtung wie angegeben. */
        private Email zweitesPostfach(EmailDirection ordnerRichtung, java.util.function.Consumer<Email> vorbereiten)
                throws Exception {
            Message msg = nachricht("<doppelt@example.org>", "kunde@kundenfirma.example", "Anfrage");
            IMAPFolder folder = mock(IMAPFolder.class);
            Email vorhanden = new Email();
            vorhanden.setId(11L);
            vorhanden.setDirection(EmailDirection.IN);
            vorhanden.setFromAddress("kunde@kundenfirma.example");
            vorhanden.setSubject("Anfrage");
            vorbereiten.accept(vorhanden);
            EmailAbsender max = new EmailAbsender();
            max.setId(5L);
            when(emailRepository.existsByMessageId("<doppelt@example.org>")).thenReturn(true);
            when(emailRepository.findByMessageId("<doppelt@example.org>")).thenReturn(Optional.of(vorhanden));
            when(emailAbsenderRepository.getReferenceById(5L)).thenReturn(max);
            service.importMessage(msg, folder, ordnerRichtung, 5L);
            return vorhanden;
        }

        @Test
        void zweitesPostfachImPosteingang_abwesenheitsnotizDiesesPostfachsGreift() throws Exception {
            zweitesPostfach(EmailDirection.IN, e -> { });

            verify(outOfOfficeResponder).handleIncomingEmail(org.mockito.ArgumentMatchers.argThat(m ->
                    Long.valueOf(5L).equals(m.postfachId()) && "kunde@kundenfirma.example".equals(m.fromAddress())));
        }

        @Test
        void abwesenheitsnotizFehlerImZweitenPostfach_zuordnungBleibtUndKeinAbbruch() throws Exception {
            org.mockito.Mockito.doThrow(new IllegalStateException("SMTP weg"))
                    .when(outOfOfficeResponder).handleIncomingEmail(any());

            Email vorhanden = zweitesPostfach(EmailDirection.IN, e -> { });

            assertThat(vorhanden.getPostfachZuordnungen()).hasSize(1);
            verify(emailRepository).save(vorhanden);
        }

        @Test
        void zweitesPostfachImGesendetOrdner_keineAbwesenheitsnotiz() throws Exception {
            zweitesPostfach(EmailDirection.OUT, e -> { });

            verify(outOfOfficeResponder, never()).handleIncomingEmail(any());
        }

        @Test
        void eigeneGesendeteMailImZweitenPostfach_keineAbwesenheitsnotiz() throws Exception {
            zweitesPostfach(EmailDirection.IN, e -> e.setDirection(EmailDirection.OUT));

            verify(outOfOfficeResponder, never()).handleIncomingEmail(any());
        }

        @Test
        void spamOderNewsletterImZweitenPostfach_keineAbwesenheitsnotiz() throws Exception {
            zweitesPostfach(EmailDirection.IN, e -> org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe.spam(e, true));
            verify(outOfOfficeResponder, never()).handleIncomingEmail(any());
        }

        @Test
        void newsletterImZweitenPostfach_keineAbwesenheitsnotiz() throws Exception {
            zweitesPostfach(EmailDirection.IN, e -> org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe.newsletter(e, true));
            verify(outOfOfficeResponder, never()).handleIncomingEmail(any());
        }

        @Test
        void schonZugeordnetWirdNichtNochmalGespeichert() throws Exception {
            Message msg = nachricht("<doppelt@example.org>");
            IMAPFolder folder = mock(IMAPFolder.class);
            EmailAbsender max = new EmailAbsender();
            max.setId(5L);
            Email vorhanden = new Email();
            vorhanden.ordnePostfachZu(max, "INBOX", 1L);
            when(emailRepository.existsByMessageId("<doppelt@example.org>")).thenReturn(true);
            when(emailRepository.findByMessageId("<doppelt@example.org>")).thenReturn(Optional.of(vorhanden));
            when(emailAbsenderRepository.getReferenceById(5L)).thenReturn(max);

            service.importMessage(msg, folder, EmailDirection.IN, 5L);

            verify(emailRepository, never()).save(any());
            verify(outOfOfficeResponder, never()).handleIncomingEmail(any());
        }

        @Test
        void ohnePostfachKeineZuordnung() throws Exception {
            Message msg = nachricht("<doppelt@example.org>");
            when(emailRepository.existsByMessageId("<doppelt@example.org>")).thenReturn(true);

            assertThat(service.importMessage(msg, mock(IMAPFolder.class), EmailDirection.IN)).isFalse();

            verify(emailRepository, never()).findByMessageId(anyString());
        }

        // ---- Sicherheits-Nachtrag 2.4: Message-ID allein reicht nicht ----

        private Message nachricht(String messageId, String von, String betreff) throws Exception {
            Message msg = nachricht(messageId);
            when(msg.getFrom()).thenReturn(von == null ? null
                    : new jakarta.mail.Address[] { new jakarta.mail.internet.InternetAddress(von) });
            // Bei falschem Absender wird der Betreff gar nicht mehr gelesen.
            org.mockito.Mockito.lenient().when(msg.getSubject()).thenReturn(betreff);
            return msg;
        }

        private Email gespeichert(String von, String betreff) {
            Email vorhanden = new Email();
            vorhanden.setId(11L);
            vorhanden.setDirection(EmailDirection.IN);
            vorhanden.setFromAddress(von);
            vorhanden.setSubject(betreff);
            return vorhanden;
        }

        private void bekannt(String messageId, Email vorhanden) {
            when(emailRepository.existsByMessageId(messageId)).thenReturn(true);
            when(emailRepository.findByMessageId(messageId)).thenReturn(Optional.of(vorhanden));
        }

        @Test
        void fremderAbsenderMitBekannterMessageIdBekommtKeinPostfach() throws Exception {
            Email vorhanden = gespeichert("kunde@example.org", "Anfrage Treppe");
            bekannt("<geheim@example.org>", vorhanden);
            Message angriff = nachricht("<geheim@example.org>", "angreifer@example.net", "Anfrage Treppe");

            assertThat(service.importMessage(angriff, mock(IMAPFolder.class), EmailDirection.IN, 5L)).isFalse();

            assertThat(vorhanden.getPostfachZuordnungen()).isEmpty();
            verify(emailRepository, never()).save(any());
            verify(emailAbsenderRepository, never()).getReferenceById(any());
        }

        @Test
        void andererBetreffMitBekannterMessageIdBekommtKeinPostfach() throws Exception {
            Email vorhanden = gespeichert("kunde@example.org", "Anfrage Treppe");
            bekannt("<geheim@example.org>", vorhanden);
            Message angriff = nachricht("<geheim@example.org>", "kunde@example.org", "Bitte hier klicken");

            service.importMessage(angriff, mock(IMAPFolder.class), EmailDirection.IN, 5L);

            assertThat(vorhanden.getPostfachZuordnungen()).isEmpty();
            verify(emailRepository, never()).save(any());
        }

        @Test
        void gleicheMailMitAnderenSchreibweisenWirdZugeordnet() throws Exception {
            Email vorhanden = gespeichert("Kunde@Example.org", "Anfrage  Treppe");
            bekannt("<doppelt@example.org>", vorhanden);
            Message msg = nachricht("<doppelt@example.org>", "Max Mustermann <kunde@example.ORG>", " anfrage treppe ");
            IMAPFolder folder = mock(IMAPFolder.class);
            when(folder.getFullName()).thenReturn("INBOX");
            EmailAbsender max = new EmailAbsender();
            max.setId(5L);
            when(emailAbsenderRepository.getReferenceById(5L)).thenReturn(max);

            service.importMessage(msg, folder, EmailDirection.IN, 5L);

            assertThat(vorhanden.getPostfachZuordnungen()).singleElement()
                    .satisfies(z -> assertThat(z.getPostfach()).isSameAs(max));
            verify(emailRepository).save(vorhanden);
        }

        @Test
        void absenderOhneInternetAdresseWirdAlsTextVerglichen() throws Exception {
            Email vorhanden = gespeichert("kunde@example.org", null);
            Message msg = mock(Message.class);
            jakarta.mail.Address roh = mock(jakarta.mail.Address.class);
            when(roh.toString()).thenReturn("kunde@example.org");
            when(msg.getFrom()).thenReturn(new jakarta.mail.Address[] { roh });

            assertThat(EmailWiedererkennung.passtZurGespeichertenMail(vorhanden, msg)).isTrue();

            when(msg.getFrom()).thenReturn(new jakarta.mail.Address[] { null });
            assertThat(EmailWiedererkennung.passtZurGespeichertenMail(vorhanden, msg)).isFalse();
            when(msg.getFrom()).thenReturn(new jakarta.mail.Address[0]);
            assertThat(EmailWiedererkennung.passtZurGespeichertenMail(vorhanden, msg)).isFalse();
        }

        @Test
        void normalisierung() {
            assertThat(EmailWiedererkennung.normalisierteAdresse(null)).isEmpty();
            assertThat(EmailWiedererkennung.normalisierteAdresse(" Max Mustermann <Max@Example.com> ")).isEqualTo("max@example.com");
            assertThat(EmailWiedererkennung.normalisierteAdresse("max@example.com>")).isEqualTo("max@example.com>");
            assertThat(EmailWiedererkennung.normalisierteAdresse("> kaputt <")).isEqualTo("> kaputt <");
            assertThat(EmailWiedererkennung.normalisierterBetreff(null)).isEmpty();
            assertThat(EmailWiedererkennung.normalisierterBetreff(" AW:\t Angebot\r\n  Treppe ")).isEqualTo("aw: angebot treppe");
            // ReDoS-Probe: lange Leerzeichenfolge ist sofort durch.
            assertThat(EmailWiedererkennung.normalisierterBetreff("a" + " ".repeat(50_000) + "b")).isEqualTo("a b");
        }

        @Test
        void verschwundeneMailWirdIgnoriert() throws Exception {
            Message msg = nachricht("<weg@example.org>");
            when(emailRepository.existsByMessageId("<weg@example.org>")).thenReturn(true);
            when(emailRepository.findByMessageId("<weg@example.org>")).thenReturn(Optional.empty());

            assertThat(service.importMessage(msg, mock(IMAPFolder.class), EmailDirection.IN, 5L)).isFalse();
            verify(emailRepository, never()).save(any());
        }
    }
}
