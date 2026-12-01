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
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.repository.EmailAbsenderRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

/**
 * Thread-Erkennung über den Betreff (Antwort-Präfixe, Klammer-Tags) und Betreff-Fallback beim
 * Import mit Teilnehmer-Prüfung. Die Header-Verknüpfung und die geerbte Zuordnung prüft
 * {@link EmailImportInhaltUndThreadTest} über den ganzen Import. Nur Dummy-Daten.
 */
@ExtendWith(MockitoExtension.class)
class EmailThreadZuordnungTest {

    @Mock private EmailRepository emailRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private SystemSettingsService systemSettingsService;
    @Mock private EmailAbsenderRepository emailAbsenderRepository;

    private EmailThreadZuordnung zuordnung;

    @BeforeEach
    void aufbauen() {
        zuordnung = new EmailThreadZuordnung(emailRepository, lieferantenRepository, systemSettingsService,
                emailAbsenderRepository, 500);
    }

    // ═══════════════════════════════════════════════════════════════
    // Subject-Normalisierung & Reply-Erkennung
    // (für Subject-basiertes Thread-Matching im Backfill, wenn
    //  In-Reply-To/References-Header fehlen)
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class SubjectNormalisierung {

        @Test
        void erkenntKlassischesReplyAmAnfang() {
            assertThat(EmailThreadZuordnung.isReplyOrForward("Re: Transfer")).isTrue();
            assertThat(EmailThreadZuordnung.isReplyOrForward("RE: Transfer")).isTrue();
            assertThat(EmailThreadZuordnung.isReplyOrForward("AW: Transfer")).isTrue();
            assertThat(EmailThreadZuordnung.isReplyOrForward("Fwd: Transfer")).isTrue();
            assertThat(EmailThreadZuordnung.isReplyOrForward("WG: Transfer")).isTrue();
            // Manche Clients lassen das Leerzeichen weg ("AW:Angebot").
            assertThat(EmailThreadZuordnung.isReplyOrForward("AW:Angebot AG-2026/06/00003")).isTrue();
            assertThat(EmailThreadZuordnung.isReplyOrForward("AW:")).isFalse();
        }

        @Test
        void erkenntReplyHinterKlammerTag() {
            // Bisheriger Bug: "[Ticket#…] RE: …" wurde NICHT als Reply erkannt,
            // weil isReplyOrForward nur am Stringanfang prüfte.
            assertThat(EmailThreadZuordnung.isReplyOrForward("[Ticket#2026050503034259] RE: Transfer bauschlosserei-mustermann.de"))
                    .isTrue();
            assertThat(EmailThreadZuordnung.isReplyOrForward("[External] AW: Angebot")).isTrue();
            assertThat(EmailThreadZuordnung.isReplyOrForward("[Bug 123] [SPAM] RE: Hinweis")).isTrue();
        }

        @Test
        void erkenntReplyNichtBeiNormalemSubject() {
            assertThat(EmailThreadZuordnung.isReplyOrForward("Transfer bauschlosserei-mustermann.de")).isFalse();
            assertThat(EmailThreadZuordnung.isReplyOrForward("[Ticket#1] Erstmeldung")).isFalse();
            assertThat(EmailThreadZuordnung.isReplyOrForward(null)).isFalse();
            assertThat(EmailThreadZuordnung.isReplyOrForward("")).isFalse();
        }

        @Test
        void normalizeEntferntReplyPrefixAmAnfang() {
            assertThat(EmailThreadZuordnung.normalizeSubject("Re: Transfer")).isEqualTo("transfer");
            assertThat(EmailThreadZuordnung.normalizeSubject("AW: Re: Fwd: Transfer")).isEqualTo("transfer");
        }

        @Test
        void normalizeEntferntReplyPrefixNachKlammerTagUndBehaeltTag() {
            // Beide Varianten ergeben dasselbe Normalisat -> matchen denselben Thread.
            String a = EmailThreadZuordnung.normalizeSubject("[Ticket#1] Transfer");
            String b = EmailThreadZuordnung.normalizeSubject("[Ticket#1] RE: Transfer");
            String c = EmailThreadZuordnung.normalizeSubject("RE: [Ticket#1] Transfer");
            String d = EmailThreadZuordnung.normalizeSubject("AW: [Ticket#1] Re: Transfer");
            assertThat(a).isEqualTo("[ticket#1] transfer");
            assertThat(b).isEqualTo(a);
            assertThat(c).isEqualTo(a);
            assertThat(d).isEqualTo(a);
        }

        @Test
        void normalizeTrenntUnterschiedlicheTicketsKorrekt() {
            // Klammer-Tag bleibt im Normalisat -> verschiedene Tickets bleiben getrennt.
            String t1 = EmailThreadZuordnung.normalizeSubject("[Ticket#1] RE: Transfer");
            String t2 = EmailThreadZuordnung.normalizeSubject("[Ticket#2] RE: Transfer");
            assertThat(t1).isNotEqualTo(t2);
        }

        @Test
        void normalizeHandhabtNullUndLeer() {
            assertThat(EmailThreadZuordnung.normalizeSubject(null)).isEmpty();
            assertThat(EmailThreadZuordnung.normalizeSubject("")).isEmpty();
            assertThat(EmailThreadZuordnung.normalizeSubject("   ")).isEmpty();
        }

        @Test
        void erkenntReplyAuchOhneSpaceNachDoppelpunkt() {
            // Im echten Postfach kam "AW:Angebot …" vor und blieb unverknüpft.
            // Falsche Treffer verhindert inzwischen die Teilnehmer-Prüfung.
            assertThat(EmailThreadZuordnung.isReplyOrForward("WG:Foo")).isTrue();
            assertThat(EmailThreadZuordnung.isReplyOrForward("FW:Bar")).isTrue();
            assertThat(EmailThreadZuordnung.isReplyOrForward("Termin: Montag")).isFalse();
        }

        @Test
        void normalizeNurReplyPrefixWirdLeer() {
            // Subject = nur Reply-Prefix → leeres Normalisat. Backfill muss
            // solche Mails skippen, damit sie nicht faelschlich gruppiert
            // werden (siehe Backfill-isBlank-Check).
            assertThat(EmailThreadZuordnung.normalizeSubject("RE: ")).isEmpty();
            assertThat(EmailThreadZuordnung.normalizeSubject("AW: ")).isEmpty();
            assertThat(EmailThreadZuordnung.normalizeSubject("Fwd: ")).isEmpty();
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // Subject-basiertes Fallback-Matching beim Live-Import
    // (findParentBySubject – greift, wenn In-Reply-To/References-Header
    //  beim Import keinen Parent liefern)
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class SubjectFallbackBeimImport {

        private Email mailMitSubject(Long id, String subject, LocalDateTime sentAt) {
            Email e = new Email();
            e.setId(id);
            e.setSubject(subject);
            e.setSentAt(sentAt);
            return e;
        }

        @Test
        void rueckgabeNullWennSubjectKeinReply() {
            Email reply = mailMitSubject(1L, "Angebot AG-2026/04/00005", LocalDateTime.now());

            Email parent = zuordnung.findParentBySubject(reply);

            assertThat(parent).isNull();
            verify(emailRepository, never()).findRecentBefore(any(), any());
        }

        @Test
        void rueckgabeNullWennNormalisatBlank() {
            // "RE: " allein → normalisiert zu "" → DB darf nicht angefasst werden.
            Email reply = mailMitSubject(1L, "RE: ", LocalDateTime.now());

            Email parent = zuordnung.findParentBySubject(reply);

            assertThat(parent).isNull();
            verify(emailRepository, never()).findRecentBefore(any(), any());
        }

        @Test
        void rueckgabeNullWennSentAtNull() {
            Email reply = mailMitSubject(1L, "AW: Angebot AG-2026/04/00005", null);

            Email parent = zuordnung.findParentBySubject(reply);

            assertThat(parent).isNull();
            verify(emailRepository, never()).findRecentBefore(any(), any());
        }

        @Test
        void waehltJuengstenKandidatVorReplyAlsParent() {
            LocalDateTime jetzt = LocalDateTime.now();
            Email reply = mailMitSubject(99L, "AW: Angebot AG-2026/04/00005 - Balkongelaender", jetzt);
            Email aelterer = mailMitSubject(1L, "Angebot AG-2026/04/00005 - Balkongelaender", jetzt.minusDays(3));
            Email juengerer = mailMitSubject(2L, "Angebot AG-2026/04/00005 - Balkongelaender", jetzt.minusHours(2));
            when(emailRepository.findRecentBefore(any(LocalDateTime.class), any(Pageable.class)))
                    .thenReturn(List.of(juengerer, aelterer));

            Email parent = zuordnung.findParentBySubject(reply);

            assertThat(parent).isNotNull();
            assertThat(parent.getId()).isEqualTo(2L);
        }

        @Test
        void ignoriertKandidatenMitAbweichendemNormalisat() {
            LocalDateTime jetzt = LocalDateTime.now();
            Email reply = mailMitSubject(99L, "AW: Angebot AG-2026/04/00005", jetzt);
            Email fremd = mailMitSubject(1L, "Rechnung RE-2026/04/00007", jetzt.minusHours(1));
            when(emailRepository.findRecentBefore(any(LocalDateTime.class), any(Pageable.class)))
                    .thenReturn(List.of(fremd));

            Email parent = zuordnung.findParentBySubject(reply);

            assertThat(parent).isNull();
        }

        @Test
        void selfMatchWirdAusgeschlossen() {
            // Re-Import: Mail liegt mit gleicher id schon im Lookback-Fenster und
            // hat sentAt == reply.sentAt (Edge-Case: gleicher Zeitstempel im
            // selben Sekundenraster). Darf NICHT zu sich selbst threaden.
            LocalDateTime jetzt = LocalDateTime.now();
            Email reply = mailMitSubject(42L, "AW: Angebot AG-2026/04/00005", jetzt);
            Email selbst = mailMitSubject(42L, "AW: Angebot AG-2026/04/00005", jetzt.minusSeconds(1));
            when(emailRepository.findRecentBefore(any(LocalDateTime.class), any(Pageable.class)))
                    .thenReturn(List.of(selbst));

            Email parent = zuordnung.findParentBySubject(reply);

            assertThat(parent).isNull();
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // Teilnehmer-Prüfung beim Betreff-Threading und Backfill-Bereinigung
    // ═══════════════════════════════════════════════════════════════

    @Nested
    class TeilnehmerPruefung {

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
        void importVerknuepftNichtMitDerAntwortEinesAnderenLieferanten() {
            Email anfrage = mail(1, EmailDirection.OUT, "info@musterbetrieb.example",
                    "angebot@lieferant-a.example, verkauf@lieferant-b.example", "Bitte um Angebot", 0);
            Email antwortA = mail(2, EmailDirection.IN, "angebot@lieferant-a.example", "info@musterbetrieb.example", "AW: Bitte um Angebot", 1);
            Email antwortB = mail(3, EmailDirection.IN, "verkauf@lieferant-b.example", "info@musterbetrieb.example", "AW: Bitte um Angebot", 2);
            when(emailRepository.findRecentBefore(any(LocalDateTime.class), any(Pageable.class)))
                    .thenReturn(List.of(antwortA, anfrage));

            assertThat(zuordnung.findParentBySubject(antwortB)).isSameAs(anfrage);
        }

        @Test
        void eigeneAdressenUmfassenPostfachLogins() {
            when(systemSettingsService.getImapUsername()).thenReturn("Postfach@Musterbetrieb.example");
            assertThat(zuordnung.eigeneAdressen()).contains("info@musterbetrieb.example", "postfach@musterbetrieb.example");
        }
    }
}
