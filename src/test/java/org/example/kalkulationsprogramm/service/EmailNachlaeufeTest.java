package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Nachläufe über gespeicherte Mails: Steuerberater-Scan ohne KI, Thread-Backfill und
 * -Bereinigung (Probelauf, idempotent) sowie lesbare Anhang-Namen. Nur Dummy-Daten.
 */
@ExtendWith(MockitoExtension.class)
class EmailNachlaeufeTest {

    @Mock private EmailRepository emailRepository;
    @Mock private EmailAttachmentRepository attachmentRepository;
    @Mock private SteuerberaterEmailProcessingService steuerberaterEmailProcessingService;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private SystemSettingsService systemSettingsService;
    @Mock private EmailAbsenderRepository emailAbsenderRepository;

    private EmailNachlaeufe nachlaeufe;

    @BeforeEach
    void aufbauen() {
        nachlaeufe = new EmailNachlaeufe(emailRepository, attachmentRepository, steuerberaterEmailProcessingService,
                new EmailThreadZuordnung(emailRepository, lieferantenRepository, systemSettingsService,
                        emailAbsenderRepository, 500));
    }

    private static Email eingehend(Long id, String von) {
        Email email = new Email();
        email.setId(id);
        email.setFromAddress(von);
        email.setDirection(EmailDirection.IN);
        return email;
    }

    @Nested
    class Steuerberater {
        /** Rückwirkender Steuerberater-Scan über alte Mails: ohne KI (BACKEND_ARCH.md). */
        @Test
        void nachlaufSteuerberaterVerarbeitetAlteMailsOhneKi() {
            Email email = eingehend(1L, "kanzlei@steuerkanzlei-test.example");
            when(emailRepository.findAll()).thenReturn(java.util.List.of(email));
            when(steuerberaterEmailProcessingService.processSteuerberaterEmail(email, false)).thenReturn(true);

            assertThat(nachlaeufe.backfillSteuerberaterEmails()).isEqualTo(1);

            verify(steuerberaterEmailProcessingService).processSteuerberaterEmail(email, false);
            verify(steuerberaterEmailProcessingService, never()).processSteuerberaterEmail(email);
        }
    }

    @Nested
    class ThreadBackfill {

        private final LocalDateTime start = LocalDateTime.of(2026, 9, 1, 8, 0);

        @BeforeEach
        void setup() {
            when(emailRepository.findDistinctFromAddressesByDirection(EmailDirection.OUT))
                    .thenReturn(List.of("info@musterbetrieb.example"));
        }

        private Email mail(long id, EmailDirection richtung, String von, String an, String betreff, int stunden) {
            Email e = new Email();
            e.setId(id);
            e.setDirection(richtung);
            e.setFromAddress(von);
            e.setRecipient(an);
            e.setSubject(betreff);
            e.setSentAt(start.plusHours(stunden));
            e.setReplies(new ArrayList<>());
            return e;
        }

        @Test
        void backfillLoestFalscheVerknuepfungUndHaengtAnDasOriginal() {
            Email anfrage = mail(1, EmailDirection.OUT, "info@musterbetrieb.example",
                    "angebot@lieferant-a.example, verkauf@lieferant-b.example", "Bitte um Angebot", 0);
            Email antwortA = mail(2, EmailDirection.IN, "angebot@lieferant-a.example", "info@musterbetrieb.example", "AW: Bitte um Angebot", 1);
            Email antwortB = mail(3, EmailDirection.IN, "verkauf@lieferant-b.example", "info@musterbetrieb.example", "AW: Bitte um Angebot", 2);
            antwortA.setParentEmail(anfrage);
            anfrage.getReplies().add(antwortA);
            antwortB.setParentEmail(antwortA); // Altlast aus reinem Betreff-Vergleich
            antwortA.getReplies().add(antwortB);
            when(emailRepository.findAll()).thenReturn(List.of(anfrage, antwortA, antwortB));

            // Der Start-Backfill löst nie etwas.
            assertThat(nachlaeufe.backfillParentEmails()).isZero();
            assertThat(antwortB.getParentEmail()).isSameAs(antwortA);

            // Probelauf zählt, ändert aber nichts.
            var probe = nachlaeufe.bereinigeThreadVerknuepfungen(true);
            assertThat(probe.getCleared()).isEqualTo(1);
            assertThat(probe.getRelinked()).isEqualTo(1);
            assertThat(probe.getProcessed()).isEqualTo(3);
            assertThat(antwortB.getParentEmail()).isSameAs(antwortA);
            verify(emailRepository, never()).save(any());

            var ergebnis = nachlaeufe.bereinigeThreadVerknuepfungen(false);

            assertThat(ergebnis.getCleared()).isEqualTo(1);
            assertThat(antwortB.getParentEmail()).isSameAs(anfrage);
            assertThat(antwortA.getParentEmail()).isSameAs(anfrage);
            assertThat(antwortA.getReplies()).doesNotContain(antwortB);
            // Idempotent: zweiter Lauf ändert nichts mehr.
            var zweiter = nachlaeufe.bereinigeThreadVerknuepfungen(false);
            assertThat(zweiter.getCleared()).isZero();
            assertThat(zweiter.getRelinked()).isZero();
        }

        @Test
        void backfillLaesstVerknuepfungenMitAnderemBetreffUnangetastet() {
            // Kam per In-Reply-To – der Betreff wurde geändert, die Verknüpfung ist echt.
            Email original = mail(1, EmailDirection.IN, "max@example.com", "info@musterbetrieb.example", "Protokoll Nr. 33", 0);
            Email folge = mail(2, EmailDirection.IN, "erika@example.org", "info@musterbetrieb.example", "Protokoll Nr. 34", 5);
            folge.setParentEmail(original);
            when(emailRepository.findAll()).thenReturn(List.of(original, folge));

            nachlaeufe.bereinigeThreadVerknuepfungen(false);

            assertThat(folge.getParentEmail()).isSameAs(original);
        }
    }

    @Nested
    class AnhangNamen {

        @Test
        @DisplayName("Kodierte Anhang-Namen werden lesbar gespeichert, andere bleiben unberührt")
        void dekodiertNurKodierteNamen() {
            EmailAttachment kodiert = anhang("=?iso-8859-1?Q?Stahltr=E4ger.pdf?=");
            EmailAttachment normal = anhang("Rechnung.pdf");
            EmailAttachment ohneName = anhang(null);
            EmailAttachment unlesbar = anhang("=?kaputt");
            when(attachmentRepository.findAll()).thenReturn(List.of(kodiert, normal, ohneName, unlesbar));

            assertThat(nachlaeufe.backfillAttachmentFilenames()).isEqualTo(1);

            assertThat(kodiert.getOriginalFilename()).isEqualTo("Stahlträger.pdf");
            assertThat(normal.getOriginalFilename()).isEqualTo("Rechnung.pdf");
            assertThat(unlesbar.getOriginalFilename()).isEqualTo("=?kaputt");
            verify(attachmentRepository).save(kodiert);
            verify(attachmentRepository, never()).save(normal);
        }

        private EmailAttachment anhang(String name) {
            EmailAttachment a = new EmailAttachment();
            a.setOriginalFilename(name);
            return a;
        }
    }
}
