package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.sun.mail.imap.IMAPFolder;

import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

/** Aufbau der neuen Mail aus einer abgerufenen Nachricht, ohne Datenbank und Mail-Server. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmailAusNachrichtTest {

    private static final long SENDEDATUM = 1_790_000_000_000L;

    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository ansprechpartnerRepository;

    private EmailAusNachricht ausNachricht;
    private final IMAPFolder ordner = mock(IMAPFolder.class);
    private final Session session = Session.getInstance(new Properties());

    @BeforeEach
    void aufbauen() throws Exception {
        LieferantEmailResolver resolver = new LieferantEmailResolver(lieferantenRepository, ansprechpartnerRepository,
                org.mockito.Mockito.mock(EigeneMailDomains.class));
        org.example.kalkulationsprogramm.domain.Lieferanten lieferant = new org.example.kalkulationsprogramm.domain.Lieferanten();
        lieferant.setId(1L);
        lieferant.setKundenEmails(new java.util.ArrayList<>(List.of("info@lieferant.example")));
        when(lieferantenRepository.findAllWithEmails()).thenReturn(List.of(lieferant));
        when(ansprechpartnerRepository.findeAlleAdressen())
                .thenReturn(java.util.List.of(new org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse(
                        1L, "max@musterstahl-handel.example", "Innendienst")));
        resolver.refresh();
        ausNachricht = new EmailAusNachricht(resolver,
                java.time.Clock.fixed(Instant.ofEpochMilli(SENDEDATUM), ZoneId.systemDefault()));
        when(ordner.getFullName()).thenReturn("INBOX");
        when(ordner.getUID(any())).thenReturn(7L);
    }

    @Nested
    class Baue {

        @Test
        @DisplayName("Übernimmt Kennung, Ordner, Absender, Empfänger, Kopie, Antwort-an, Prüfergebnisse, Betreff und Datum")
        void uebernimmtKopfzeilen() throws Exception {
            Message msg = nachricht(Map.of(
                    "Reply-To", List.of("antwort@kunde.example"),
                    "Authentication-Results", List.of("mx1; spf=pass")));

            Email email = ausNachricht.baue(msg, ordner, "<kopf@example.org>", false, EmailDirection.IN);

            assertThat(email.getMessageId()).isEqualTo("<kopf@example.org>");
            assertThat(email.getDirection()).isEqualTo(EmailDirection.IN);
            assertThat(email.getImapFolder()).isEqualTo("INBOX");
            assertThat(email.getImapUid()).isEqualTo(7L);
            assertThat(email.getFromAddress()).isEqualTo("max.mustermann@kunde.example");
            assertThat(email.getRecipient()).isEqualTo("info@musterbetrieb.example");
            assertThat(email.getCc()).isEqualTo("buero@musterbetrieb.example");
            assertThat(email.getReplyToAddress()).isEqualTo("antwort@kunde.example");
            assertThat(email.getAuthenticationResults()).isEqualTo("mx1; spf=pass");
            assertThat(email.getSubject()).isEqualTo("Anfrage Carport");
            assertThat(email.getSentAt()).isEqualTo(
                    LocalDateTime.ofInstant(Instant.ofEpochMilli(SENDEDATUM), ZoneId.systemDefault()));
            assertThat(email.isRead()).isFalse();
            assertThat(email.isNewsletter()).isFalse();
            assertThat(email.getId()).isNull();
        }

        @Test
        @DisplayName("Ohne Datumszeile gilt die Empfangszeit des Servers (für Sortierung und Altbestand-Regel)")
        void ohneDatumGiltEmpfangszeit() throws Exception {
            Message vorlage = nachricht(Map.of());
            vorlage.removeHeader("Date");
            ByteArrayOutputStream roh = new ByteArrayOutputStream();
            vorlage.writeTo(roh);
            Date empfangen = new Date(SENDEDATUM + 60_000L);
            Message msg = new MimeMessage(session, new ByteArrayInputStream(roh.toByteArray())) {
                @Override
                public Date getReceivedDate() {
                    return empfangen;
                }
            };

            Email email = ausNachricht.baue(msg, ordner, "<kopf@example.org>", false, EmailDirection.IN);

            assertThat(email.getSentAt()).isEqualTo(
                    LocalDateTime.ofInstant(empfangen.toInstant(), ZoneId.systemDefault()));
        }

        @Test
        @DisplayName("Altbestand richtet sich nach der Empfangszeit des Servers, nicht nach der Datumszeile")
        void altbestandNachEmpfangszeit() throws Exception {
            long vierTage = 4L * 24 * 60 * 60 * 1000;
            Message alteDatumszeile = mitEmpfangszeit(new Date(SENDEDATUM - vierTage), new Date(SENDEDATUM));
            Message alteEmpfangszeit = mitEmpfangszeit(new Date(SENDEDATUM), new Date(SENDEDATUM - vierTage));
            Message ohneEmpfangszeit = mitEmpfangszeit(new Date(SENDEDATUM - vierTage), null);

            assertThat(ausNachricht.istAltbestand(alteDatumszeile)).isFalse();
            assertThat(ausNachricht.istAltbestand(alteEmpfangszeit)).isTrue();
            assertThat(ausNachricht.istAltbestand(ohneEmpfangszeit)).isFalse();
        }

        @Test
        @DisplayName("Ohne Antwort-an-Kopfzeile bleibt das Feld leer (nicht der Absender), lange Prüfergebnisse werden gekürzt")
        void ohneReplyToUndGekuerzteAuthResults() throws Exception {
            Message msg = nachricht(Map.of("Authentication-Results", List.of("x".repeat(2500))));

            Email email = ausNachricht.baue(msg, ordner, "<kopf@example.org>", false, EmailDirection.IN);

            assertThat(email.getReplyToAddress()).isNull();
            assertThat(email.getAuthenticationResults()).hasSize(2000);
        }

        @Test
        @DisplayName("Gesendete Mails gelten als gelesen")
        void gesendetIstGelesen() throws Exception {
            Email email = ausNachricht.baue(nachricht(Map.of()), ordner, "<kopf@example.org>", false,
                    EmailDirection.OUT);

            assertThat(email.isRead()).isTrue();
        }

        @Test
        @DisplayName("Gesperrter Absender wird nicht mehr verworfen: die Mail entsteht, der Kern ordnet sie in Spam ein")
        void gesperrterAbsenderWirdNichtVerworfen() throws Exception {
            Message msg = nachricht(Map.of());
            msg.setFrom(new InternetAddress("Max.Mustermann@Kunde.example"));

            Email email = ausNachricht.baue(msg, ordner, "<kopf@example.org>", false, EmailDirection.IN);

            assertThat(email).isNotNull();
            assertThat(email.getEinordnung().istEingeordnet()).as("einordnen tut nur der Kern").isFalse();
        }

        @Test
        @DisplayName("Fehlt der Absender, entsteht die Mail trotzdem, ohne Sperrprüfung")
        void ohneAbsender() throws Exception {
            Message msg = nachricht(Map.of());
            msg.removeHeader("From");

            Email email = ausNachricht.baue(msg, ordner, "<kopf@example.org>", true, EmailDirection.IN);

            assertThat(email).isNotNull();
            assertThat(email.getFromAddress()).isNull();
        }
    }

    @Nested
    class AbsenderUndAnbieter {

        @Test
        @DisplayName("Anzeigename des Absenders wird bereinigt gespeichert")
        void anzeigename() throws Exception {
            Message msg = nachricht(Map.of());
            msg.setFrom(new InternetAddress("info@xyz-shop.example", "Sparkasse\u0007 Musterstadt", "UTF-8"));

            Email email = ausNachricht.baue(msg, ordner, "<kopf@example.org>", false, EmailDirection.IN);

            assertThat(email.getFromAddress()).isEqualTo("info@xyz-shop.example");
            assertThat(email.getFromAnzeigename()).isEqualTo("Sparkasse Musterstadt");
        }

        @Test
        @DisplayName("Ohne Anzeigenamen bleibt das Feld leer")
        void ohneAnzeigename() throws Exception {
            Email email = ausNachricht.baue(nachricht(Map.of()), ordner, "<kopf@example.org>", false,
                    EmailDirection.IN);

            assertThat(email.getFromAnzeigename()).isNull();
        }

        @Test
        @DisplayName("Spam-Kennzeichnung des Anbieters wird erkannt")
        void anbieterSpam() throws Exception {
            assertThat(ausNachricht.anbieterMeldetSpam(nachricht(Map.of("X-Spam-Flag", List.of("YES"))))).isTrue();
            assertThat(ausNachricht.anbieterMeldetSpam(nachricht(Map.of(
                    "X-Forefront-Antispam-Report", List.of("CIP:192.0.2.1;SCL:7;SFV:SPM"))))).isTrue();
            assertThat(ausNachricht.anbieterMeldetSpam(nachricht(Map.of("X-Spam-Status", List.of("No, score=1.0")))))
                    .isFalse();
            assertThat(ausNachricht.anbieterMeldetSpam(nachricht(Map.of()))).isFalse();
        }
    }

    @Nested
    class Newsletter {

        @Test
        @DisplayName("Ohne Abmelde-Kopfzeile: kein Hinweis, keine Lieferanten-Abfrage")
        void ohneAbmeldung() throws Exception {
            Email email = new Email();
            email.setFromAddress("max.mustermann@kunde.example");

            boolean abmeldeKopf = ausNachricht.hatAbmeldeKopf(nachricht(Map.of()), email);

            assertThat(abmeldeKopf).isFalse();
        }

        @Test
        @DisplayName("Abmelde-Kopfzeile von fremder Domain: Newsletter-Hinweis")
        void abmeldungFremd() throws Exception {
            Email email = new Email();
            email.setFromAddress("max.mustermann@Kunde.example");

            boolean abmeldeKopf = ausNachricht.hatAbmeldeKopf(
                    nachricht(Map.of("List-Unsubscribe", List.of("<mailto:ab@kunde.example>"))), email);

            assertThat(abmeldeKopf).isTrue();
        }

        @Test
        @DisplayName("Abmelde-Kopfzeile von Lieferanten-Domain: kein Hinweis")
        void abmeldungLieferant() throws Exception {
            Email email = new Email();
            email.setFromAddress("max.mustermann@lieferant.example");

            boolean abmeldeKopf = ausNachricht.hatAbmeldeKopf(
                    nachricht(Map.of("List-Unsubscribe", List.of("<mailto:ab@lieferant.example>"))), email);

            assertThat(abmeldeKopf).isFalse();
        }

        @Test
        @DisplayName("Abmelde-Kopfzeile von einer Domain, die nur ein Ansprechpartner kennt: kein Hinweis")
        void abmeldungAnsprechpartnerDomain() throws Exception {
            Email email = new Email();
            email.setFromAddress("rechnung@musterstahl-handel.example");

            boolean abmeldeKopf = ausNachricht.hatAbmeldeKopf(
                    nachricht(Map.of("List-Unsubscribe", List.of("<mailto:ab@musterstahl-handel.example>"))), email);

            assertThat(abmeldeKopf).isFalse();
        }

        @Test
        @DisplayName("Abmelde-Kopfzeile ohne Absender-Adresse: Newsletter-Hinweis")
        void abmeldungOhneAbsender() throws Exception {
            Email email = new Email();

            boolean abmeldeKopf = ausNachricht.hatAbmeldeKopf(
                    nachricht(Map.of("List-Unsubscribe", List.of("<mailto:ab@kunde.example>"))), email);

            assertThat(abmeldeKopf).isTrue();
        }
    }

    /** Nachricht mit Datumszeile {@code gesendet} und Empfangszeit des Servers {@code empfangen}. */
    private Message mitEmpfangszeit(Date gesendet, Date empfangen) throws Exception {
        Message vorlage = nachricht(Map.of());
        vorlage.setSentDate(gesendet);
        ByteArrayOutputStream roh = new ByteArrayOutputStream();
        vorlage.writeTo(roh);
        return new MimeMessage(session, new ByteArrayInputStream(roh.toByteArray())) {
            @Override
            public Date getReceivedDate() {
                return empfangen;
            }
        };
    }

    /** Nachricht wie vom Server: einmal geschrieben und wieder eingelesen. */
    private Message nachricht(Map<String, List<String>> kopfzeilen) throws Exception {
        MimeMessage entwurf = new MimeMessage(session) {
            @Override
            protected void updateMessageID() throws jakarta.mail.MessagingException {
                setHeader("Message-ID", "<kopf@example.org>");
            }
        };
        entwurf.setFrom(new InternetAddress("max.mustermann@kunde.example"));
        entwurf.setRecipients(Message.RecipientType.TO, "info@musterbetrieb.example");
        entwurf.setRecipients(Message.RecipientType.CC, "buero@musterbetrieb.example");
        entwurf.setSubject("Anfrage Carport", "UTF-8");
        entwurf.setSentDate(new Date(SENDEDATUM));
        entwurf.setText("Hallo", "UTF-8");
        for (Map.Entry<String, List<String>> kopf : kopfzeilen.entrySet()) {
            for (String wert : kopf.getValue()) {
                entwurf.addHeader(kopf.getKey(), wert);
            }
        }
        entwurf.saveChanges();
        ByteArrayOutputStream roh = new ByteArrayOutputStream();
        entwurf.writeTo(roh);
        return new MimeMessage(session, new ByteArrayInputStream(roh.toByteArray()));
    }
}
