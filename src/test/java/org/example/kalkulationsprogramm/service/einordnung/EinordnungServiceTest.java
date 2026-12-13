package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailBlacklistEntry;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.SteuerberaterKontakt;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.EmailBlacklistRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.SpamUrteilRepository;
import org.example.kalkulationsprogramm.service.mail.EigeneAdressen;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.SpamUrteilArt;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.UrteilQuelle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class EinordnungServiceTest {

    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 12, 13, 10, 0);
    private static final String NUTZER = "max.mustermann";

    @Mock private SpamPruefer pruefer;
    @Mock private SpamUrteilRepository urteile;
    @Mock private EmailBlacklistRepository sperrliste;
    @Mock private EmailRepository emails;
    @Mock private ApplicationEventPublisher ereignisse;
    @Mock private EigeneAdressen eigeneAdressen;

    private EinordnungService kern;

    @BeforeEach
    void setUp() {
        Clock uhr = Clock.fixed(Instant.parse("2026-12-13T09:00:00Z"), ZoneId.of("Europe/Berlin"));
        kern = new EinordnungService(pruefer, urteile, sperrliste, emails, ereignisse, eigeneAdressen, uhr);
    }

    private static Email mail(long id) {
        Email email = new Email();
        email.setId(id);
        email.setDirection(EmailDirection.IN);
        email.setFromAddress("max@mustermann.example");
        return email;
    }

    private static Email eingeordnet(long id, EinordnungKategorie kategorie, EinordnungQuelle quelle) {
        Email email = mail(id);
        email.getEinordnung().setze(kategorie, quelle, "ALT", null, JETZT.minusDays(5));
        return email;
    }

    private static final ImportHinweise ABMELDE_KOPF = new ImportHinweise(true, false, true, false);
    private static final ImportHinweise NEU = new ImportHinweise(false, false, true, false);

    private static SpamEntscheidung.Ergebnis ohneVerdacht(EinordnungKategorie kategorie, String belege) {
        return new SpamEntscheidung.Ergebnis(kategorie, false, belege, false);
    }

    private SpamUrteil gespeichertesUrteil() {
        ArgumentCaptor<SpamUrteil> captor = ArgumentCaptor.forClass(SpamUrteil.class);
        verify(urteile).save(captor.capture());
        return captor.getValue();
    }

    @Nested
    class AutomatischEinordnen {

        @Test
        void neueMailBekommtKategorieUndBelegeDerErkennung() {
            Email email = mail(1);
            given(pruefer.pruefe(email, ABMELDE_KOPF)).willReturn(
                    ohneVerdacht(EinordnungKategorie.NEWSLETTER, "ABMELDE_KOPF,PUNKTE_12"));

            kern.ordneAutomatischEin(email, ABMELDE_KOPF);

            Einordnung e = email.getEinordnung();
            assertThat(e.getKategorie()).isEqualTo(EinordnungKategorie.NEWSLETTER);
            assertThat(e.getQuelle()).isEqualTo(EinordnungQuelle.AUTOMATISCH);
            assertThat(e.getBelege()).isEqualTo("ABMELDE_KOPF,PUNKTE_12");
            assertThat(e.getRegelVersion()).isEqualTo(SpamPruefer.REGEL_VERSION);
            assertThat(e.getEingeordnetAm()).isEqualTo(JETZT);
            verify(ereignisse).publishEvent(new EinordnungGeaendert(1L, null, EinordnungKategorie.NEWSLETTER,
                    EinordnungQuelle.AUTOMATISCH, null));
            verifyNoInteractions(urteile);
        }

        @Test
        void automatikUeberschreibtHandNie() {
            Email email = eingeordnet(2, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.HAND);

            kern.ordneAutomatischEin(email, ImportHinweise.KEINE);

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.HAND);
            verifyNoInteractions(pruefer, ereignisse);
        }

        @Test
        void automatikUeberschreibtSchutzNie() {
            Email email = eingeordnet(3, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.SCHUTZ);

            kern.ordneAutomatischEin(email, ImportHinweise.KEINE);

            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.SCHUTZ);
            verifyNoInteractions(pruefer, ereignisse);
        }

        @Test
        void schonEingeordneteMailWirdNieNeuBewertet() {
            Email email = eingeordnet(4, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);

            kern.ordneAutomatischEin(email, ImportHinweise.KEINE);

            verifyNoInteractions(pruefer);
            assertThat(email.getEinordnung().getBelege()).isEqualTo("ALT");
        }

        @Test
        void fehlerInDerBewertungLaesstKategorieLeer() {
            Email email = mail(5);
            given(pruefer.pruefe(any(), any())).willThrow(new IllegalStateException("kaputt"));

            kern.ordneAutomatischEin(email, ImportHinweise.KEINE);

            assertThat(email.getEinordnung().istEingeordnet()).isFalse();
            verifyNoInteractions(ereignisse);
        }

        @Test
        void mailEinesGesperrtenAbsendersLandetVonHandImSpam() {
            Email email = mail(6);
            given(sperrliste.existsByEmailAddress("max@mustermann.example")).willReturn(true);

            kern.ordneAutomatischEin(email, ImportHinweise.KEINE);

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.SPAM);
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.HAND);
            assertThat(email.getEinordnung().getBelege()).isEqualTo("GESPERRT");
            verifyNoInteractions(pruefer, urteile);
        }

        @Test
        void eigeneAdresseAufAlterSperrlisteFuehrtNichtZuSpam() {
            Email email = mail(9);
            given(sperrliste.existsByEmailAddress("max@mustermann.example")).willReturn(true);
            given(eigeneAdressen.istEigene("max@mustermann.example")).willReturn(true);
            given(pruefer.pruefe(email, ImportHinweise.KEINE)).willReturn(
                    ohneVerdacht(EinordnungKategorie.POSTEINGANG, "PUNKTE_3"));

            kern.ordneAutomatischEin(email, ImportHinweise.KEINE);

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.AUTOMATISCH);
        }

        @Test
        void zugeordneteMailEinesGesperrtenAbsendersWirdNormalBewertet() {
            Email email = mail(8);
            email.assignToProjekt(new Projekt());
            given(pruefer.pruefe(email, ImportHinweise.KEINE)).willReturn(
                    ohneVerdacht(EinordnungKategorie.POSTEINGANG, "ZUGEORDNET"));

            kern.ordneAutomatischEin(email, ImportHinweise.KEINE);

            verifyNoInteractions(sperrliste);
            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.AUTOMATISCH);
        }

        @Test
        void ausgehendeMailWirdNichtGegenDieSperrlisteGeprueft() {
            Email email = mail(7);
            email.setDirection(EmailDirection.OUT);
            given(pruefer.pruefe(email, ImportHinweise.KEINE)).willReturn(
                    ohneVerdacht(EinordnungKategorie.POSTEINGANG, "AUSGEHEND"));

            kern.ordneAutomatischEin(email, ImportHinweise.KEINE);

            verifyNoInteractions(sperrliste);
            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
        }

        @Test
        void unklareNeueMailBekommtVerdachtUndKiPruefungNachDemCommit() {
            Email email = mail(20);
            given(pruefer.pruefe(email, NEU)).willReturn(new SpamEntscheidung.Ergebnis(
                    EinordnungKategorie.POSTEINGANG, true, "VERDACHT_UNKLAR,PUNKTE_55", true));

            kern.ordneAutomatischEin(email, NEU);

            assertThat(email.getEinordnung().getVerdacht()).isEqualTo(EinordnungVerdacht.SPAM);
            assertThat(email.getEinordnung().getBelege()).isEqualTo("VERDACHT_UNKLAR,PUNKTE_55");
            verify(ereignisse).publishEvent(new SpamKiPruefungAngefragt(20L));
        }

        @Test
        void imNachlaufGibtEsNieEineKiPruefung() {
            Email email = mail(21);
            given(pruefer.pruefe(email, ImportHinweise.KEINE)).willReturn(new SpamEntscheidung.Ergebnis(
                    EinordnungKategorie.POSTEINGANG, true, "VERDACHT_UNKLAR,PUNKTE_55", true));

            kern.ordneAutomatischEin(email, ImportHinweise.KEINE);

            assertThat(email.getEinordnung().hatVerdacht()).isTrue();
            verify(ereignisse, never()).publishEvent(any(SpamKiPruefungAngefragt.class));
        }

        @Test
        void verdachtOhneKiPruefungFragtDieKiNicht() {
            Email email = mail(22);
            given(pruefer.pruefe(email, NEU)).willReturn(new SpamEntscheidung.Ergebnis(
                    EinordnungKategorie.POSTEINGANG, true, "VERDACHT_ABSENDERNAME,PUNKTE_10", false));

            kern.ordneAutomatischEin(email, NEU);

            assertThat(email.getEinordnung().hatVerdacht()).isTrue();
            verify(ereignisse, never()).publishEvent(any(SpamKiPruefungAngefragt.class));
        }
    }

    @Nested
    class KiUrteil {

        private Email offenerVerdacht(long id) {
            Email email = mail(id);
            email.getEinordnung().setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH,
                    "VERDACHT_UNKLAR,PUNKTE_55", SpamPruefer.REGEL_VERSION, JETZT.minusMinutes(1),
                    EinordnungVerdacht.SPAM);
            given(emails.findByIdZumEinordnen(id)).willReturn(Optional.of(email));
            return email;
        }

        @Test
        void sichererSpamGehtInDenSpam() {
            Email email = offenerVerdacht(30);

            kern.uebernimmKiUrteil(30L, new SpamKiUrteil(SpamKiUrteil.KiKategorie.SPAM, true));

            Einordnung e = email.getEinordnung();
            assertThat(e.getKategorie()).isEqualTo(EinordnungKategorie.SPAM);
            assertThat(e.getQuelle()).isEqualTo(EinordnungQuelle.AUTOMATISCH);
            assertThat(e.hatVerdacht()).isFalse();
            assertThat(e.getBelege()).isEqualTo("KI_SPAM,PUNKTE_55");
            verifyNoInteractions(urteile);
        }

        @Test
        void sichererNewsletterUndSichereEchteMail() {
            Email newsletter = offenerVerdacht(31);
            Email echt = offenerVerdacht(32);

            kern.uebernimmKiUrteil(31L, new SpamKiUrteil(SpamKiUrteil.KiKategorie.NEWSLETTER, true));
            kern.uebernimmKiUrteil(32L, new SpamKiUrteil(SpamKiUrteil.KiKategorie.ECHT, true));

            assertThat(newsletter.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.NEWSLETTER);
            assertThat(newsletter.getEinordnung().getBelege()).isEqualTo("KI_NEWSLETTER,PUNKTE_55");
            assertThat(echt.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(echt.getEinordnung().hatVerdacht()).isFalse();
            assertThat(echt.getEinordnung().getBelege()).isEqualTo("KI_ECHT,PUNKTE_55");
        }

        @Test
        void sichereEchteMailMitHohenPunktenBehaeltDenVerdacht() {
            // Schutz gegen Prompt-Injection: Ab 60 Punkten darf „echt“ den Warnhinweis nicht entfernen.
            Email email = mail(40);
            email.getEinordnung().setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH,
                    "VERDACHT_UNKLAR,PUNKTE_60", SpamPruefer.REGEL_VERSION, JETZT.minusMinutes(1),
                    EinordnungVerdacht.SPAM);
            given(emails.findByIdZumEinordnen(40L)).willReturn(Optional.of(email));

            kern.uebernimmKiUrteil(40L, new SpamKiUrteil(SpamKiUrteil.KiKategorie.ECHT, true));

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(email.getEinordnung().hatVerdacht()).isTrue();
            assertThat(email.getEinordnung().getBelege()).isEqualTo("VERDACHT_UNKLAR,PUNKTE_60");
            assertThat(SpamVerdachtGrund.text(email.getEinordnung())).isEqualTo("Die Prüfung war nicht eindeutig.");
        }

        @Test
        void sichereEchteMailOhnePunkteBelegBehaeltDenVerdacht() {
            Email email = mail(41);
            email.getEinordnung().setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH,
                    "VERDACHT_UNKLAR", SpamPruefer.REGEL_VERSION, JETZT.minusMinutes(1), EinordnungVerdacht.SPAM);
            given(emails.findByIdZumEinordnen(41L)).willReturn(Optional.of(email));

            kern.uebernimmKiUrteil(41L, new SpamKiUrteil(SpamKiUrteil.KiKategorie.ECHT, true));

            assertThat(email.getEinordnung().hatVerdacht()).isTrue();
            assertThat(email.getEinordnung().getBelege()).isEqualTo("VERDACHT_UNKLAR");
        }

        @Test
        void unsichereKiLaesstDenVerdachtMitNeuemGrund() {
            Email email = offenerVerdacht(33);

            kern.uebernimmKiUrteil(33L, new SpamKiUrteil(SpamKiUrteil.KiKategorie.SPAM, false));

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(email.getEinordnung().hatVerdacht()).isTrue();
            assertThat(email.getEinordnung().getBelege()).isEqualTo("VERDACHT_KI_UNSICHER,PUNKTE_55");
            assertThat(SpamVerdachtGrund.text(email.getEinordnung())).isEqualTo("Die KI war sich nicht sicher.");
        }

        @Test
        void entscheidungVonHandGewinnt() {
            Email email = mail(34);
            email.getEinordnung().setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.HAND, "KEIN_SPAM", null,
                    JETZT);
            given(emails.findByIdZumEinordnen(34L)).willReturn(Optional.of(email));

            kern.uebernimmKiUrteil(34L, new SpamKiUrteil(SpamKiUrteil.KiKategorie.SPAM, true));

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.HAND);
            verifyNoInteractions(ereignisse);
        }

        @Test
        void inzwischenZugeordneteMailWirdNieSpam() {
            Email email = offenerVerdacht(35);
            email.assignToProjekt(new Projekt());

            kern.uebernimmKiUrteil(35L, new SpamKiUrteil(SpamKiUrteil.KiKategorie.SPAM, true));

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
        }

        @Test
        void verschwundeneMailIstKeinFehler() {
            given(emails.findByIdZumEinordnen(36L)).willReturn(Optional.empty());

            kern.uebernimmKiUrteil(36L, new SpamKiUrteil(SpamKiUrteil.KiKategorie.SPAM, true));

            verifyNoInteractions(ereignisse);
        }

        @Test
        void datenNurSolangeDieMailAufDieKiWartet() {
            Email wartet = mail(37);
            wartet.setFromAnzeigename("Max Mustermann");
            wartet.getEinordnung().setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH,
                    "VERDACHT_UNKLAR,PUNKTE_55", SpamPruefer.REGEL_VERSION, JETZT, EinordnungVerdacht.SPAM);
            Email vonHand = mail(38);
            vonHand.getEinordnung().setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.HAND, "HAND",
                    SpamPruefer.REGEL_VERSION, JETZT);
            given(emails.findById(37L)).willReturn(Optional.of(wartet));
            given(emails.findById(38L)).willReturn(Optional.of(vonHand));
            given(emails.findById(39L)).willReturn(Optional.empty());

            assertThat(kern.datenFuerKiPruefung(37L)).get()
                    .extracting(SpamKiPruefung.Daten::name).isEqualTo("Max Mustermann");
            assertThat(kern.datenFuerKiPruefung(38L)).isEmpty();
            assertThat(kern.datenFuerKiPruefung(39L)).isEmpty();
        }
    }

    @Nested
    class VonHand {

        @Test
        void keinSpamLoeschtDenVerdacht() {
            Email email = mail(40);
            email.getEinordnung().setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH,
                    "VERDACHT_UNKLAR,PUNKTE_55", SpamPruefer.REGEL_VERSION, JETZT, EinordnungVerdacht.SPAM);
            given(urteile.findByEmailId(40L)).willReturn(Optional.empty());

            kern.entscheideVonHand(email, HandEntscheidung.KEIN_SPAM, NUTZER);

            assertThat(email.getEinordnung().hatVerdacht()).isFalse();
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.HAND);
            assertThat(gespeichertesUrteil().getUrteil()).isEqualTo(SpamUrteilArt.KEIN_SPAM);
        }

        @Test
        void istSpamSchreibtSpamUndUrteilVonHand() {
            Email email = eingeordnet(10, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.SCHUTZ);
            given(urteile.findByEmailId(10L)).willReturn(Optional.empty());

            kern.entscheideVonHand(email, HandEntscheidung.SPAM, NUTZER);

            assertThat(email.isSpam()).isTrue();
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.HAND);
            assertThat(email.getEinordnung().getEingeordnetAm()).isEqualTo(JETZT);
            SpamUrteil urteil = gespeichertesUrteil();
            assertThat(urteil.getUrteil()).isEqualTo(SpamUrteilArt.SPAM);
            assertThat(urteil.getQuelle()).isEqualTo(UrteilQuelle.HAND);
            assertThat(urteil.getEmail()).isSameAs(email);
            verify(ereignisse).publishEvent(new EinordnungGeaendert(10L, EinordnungKategorie.POSTEINGANG,
                    EinordnungKategorie.SPAM, EinordnungQuelle.HAND, NUTZER));
        }

        @Test
        void keinSpamHoltInPosteingangUrteiltUndHebtSperreAuf() {
            Email email = eingeordnet(11, EinordnungKategorie.SPAM, EinordnungQuelle.AUTOMATISCH);
            EmailBlacklistEntry sperre = new EmailBlacklistEntry("max@mustermann.example");
            given(sperrliste.findByEmailAddress("max@mustermann.example")).willReturn(Optional.of(sperre));
            SpamUrteil altesUrteil = new SpamUrteil(email, SpamUrteilArt.SPAM, UrteilQuelle.HAND, JETZT.minusDays(1));
            given(urteile.findByEmailId(11L)).willReturn(Optional.of(altesUrteil));

            kern.entscheideVonHand(email, HandEntscheidung.KEIN_SPAM, NUTZER);

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(altesUrteil.getUrteil()).isEqualTo(SpamUrteilArt.KEIN_SPAM);
            assertThat(altesUrteil.getQuelle()).isEqualTo(UrteilQuelle.HAND);
            assertThat(altesUrteil.getErstelltAm()).isEqualTo(JETZT);
            verify(sperrliste).delete(sperre);
        }

        @Test
        void newsletterBestaetigenSchreibtKeinUrteil() {
            Email email = eingeordnet(12, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);

            kern.entscheideVonHand(email, HandEntscheidung.NEWSLETTER, NUTZER);

            assertThat(email.isNewsletter()).isTrue();
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.HAND);
            verifyNoInteractions(urteile, sperrliste);
        }

        @Test
        void keinNewsletterHoltInPosteingangOhneUrteil() {
            Email email = eingeordnet(13, EinordnungKategorie.NEWSLETTER, EinordnungQuelle.AUTOMATISCH);

            kern.entscheideVonHand(email, HandEntscheidung.KEIN_NEWSLETTER, NUTZER);

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            verifyNoInteractions(urteile, sperrliste);
        }

        @Test
        void zugeordneteMailWirdVonHandNieSpam() {
            Email projektMail = eingeordnet(15, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);
            projektMail.assignToProjekt(new Projekt());
            Email steuerMail = eingeordnet(16, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.SCHUTZ);
            steuerMail.setSteuerberater(new SteuerberaterKontakt());

            for (Email email : List.of(projektMail, steuerMail)) {
                assertThatThrownBy(() -> kern.entscheideVonHand(email, HandEntscheidung.SPAM, NUTZER))
                        .isInstanceOf(UngueltigeEingabeException.class)
                        .hasMessage("Diese E-Mail ist zugeordnet und kann nicht als Spam markiert werden.");
                assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            }
            verifyNoInteractions(urteile, ereignisse);
        }

        @Test
        void zugeordneteMailDarfWeiterhinNewsletterWerden() {
            Email email = eingeordnet(17, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);
            email.setLieferant(new Lieferanten());

            kern.entscheideVonHand(email, HandEntscheidung.NEWSLETTER, NUTZER);

            assertThat(email.isNewsletter()).isTrue();
        }

        @Test
        void gleicheKategorieAendertEingeordnetAmNichtUndMeldetNichts() {
            Email email = eingeordnet(14, EinordnungKategorie.NEWSLETTER, EinordnungQuelle.AUTOMATISCH);

            kern.entscheideVonHand(email, HandEntscheidung.NEWSLETTER, NUTZER);

            assertThat(email.getEinordnung().getEingeordnetAm()).isEqualTo(JETZT.minusDays(5));
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.HAND);
            verifyNoInteractions(ereignisse);
        }
    }

    @Nested
    class Schuetzen {

        @Test
        void zuordnungVonHandSchuetztUndUrteiltStill() {
            Email email = eingeordnet(20, EinordnungKategorie.SPAM, EinordnungQuelle.AUTOMATISCH);

            kern.schuetze(email, Schutzgrund.ZUORDNUNG_VON_HAND);

            assertThat(email.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(email.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.SCHUTZ);
            assertThat(email.getEinordnung().getBelege()).isEqualTo("ZUORDNUNG_VON_HAND");
            verify(urteile).urteileStillFallsOhneUrteil(20L, JETZT);
            verify(urteile, never()).save(any());
        }

        @Test
        void stillesUrteilNachZweiMonatenLaeuftUeberDasIdempotenteEinfuegen() {
            // Ob schon ein Urteil existiert, entscheidet die Datenbank (kein Wettlauf mit dem 03:10-Lauf)
            Email email = eingeordnet(22, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);

            kern.urteileStill(email);

            verify(urteile).urteileStillFallsOhneUrteil(22L, JETZT);
            verify(urteile, never()).findByEmailId(any());
            assertThat(email.getEinordnung().getQuelle()).as("Kategorie bleibt unberührt")
                    .isEqualTo(EinordnungQuelle.AUTOMATISCH);
        }

        @Test
        void stillesUrteilFuerNochNichtGespeicherteMailUeberDieEntity() {
            Email email = new Email();
            email.setDirection(EmailDirection.OUT);

            kern.urteileStill(email);

            SpamUrteil urteil = gespeichertesUrteil();
            assertThat(urteil.getUrteil()).isEqualTo(SpamUrteilArt.KEIN_SPAM);
            assertThat(urteil.getQuelle()).isEqualTo(UrteilQuelle.STILL);
        }
    }

    /** Neuer Kontakt: automatischer Spam von seiner Adresse war ein Fehlalarm. */
    @Nested
    class BekannterKontakt {

        @Test
        void automatischerSpamKommtGeschuetztInDenPosteingangUndWirdGesperrtGeladen() {
            Email a = eingeordnet(30, EinordnungKategorie.SPAM, EinordnungQuelle.AUTOMATISCH);
            Email b = eingeordnet(31, EinordnungKategorie.SPAM, EinordnungQuelle.AUTOMATISCH);
            given(emails.findAllByIdZumEinordnen(List.of(30L, 31L))).willReturn(List.of(a, b));

            int geschuetzt = kern.schuetzeAlsBekanntenKontakt(List.of(30L, 31L));

            assertThat(geschuetzt).isEqualTo(2);
            for (Email mail : List.of(a, b)) {
                assertThat(mail.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
                assertThat(mail.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.SCHUTZ);
                assertThat(mail.getEinordnung().getBelege()).isEqualTo("BEKANNTER_KONTAKT");
            }
            verify(urteile).urteileStillFallsOhneUrteil(30L, JETZT);
            verify(urteile).urteileStillFallsOhneUrteil(31L, JETZT);
            verify(urteile, never()).findByEmailId(any());
            verify(emails, never()).findAllById(any());
        }

        @Test
        void spamVonHandBleibtSpam() {
            // Unter der Zeilensperre gelesen: Ein „Als Spam markieren“, das vorher committet hat, ist sichtbar.
            Email vonHand = eingeordnet(32, EinordnungKategorie.SPAM, EinordnungQuelle.HAND);
            given(emails.findAllByIdZumEinordnen(List.of(32L))).willReturn(List.of(vonHand));

            assertThat(kern.schuetzeAlsBekanntenKontakt(List.of(32L))).isZero();

            assertThat(vonHand.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.SPAM);
            assertThat(vonHand.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.HAND);
            verifyNoInteractions(urteile);
        }

        @Test
        void mailImPapierkorbBleibtImPapierkorb() {
            Email geloescht = eingeordnet(33, EinordnungKategorie.SPAM, EinordnungQuelle.AUTOMATISCH);
            geloescht.setDeletedAt(JETZT.minusDays(3));
            given(emails.findAllByIdZumEinordnen(List.of(33L))).willReturn(List.of(geloescht));

            kern.schuetzeAlsBekanntenKontakt(List.of(33L));

            assertThat(geloescht.getDeletedAt()).isEqualTo(JETZT.minusDays(3));
            assertThat(geloescht.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.SCHUTZ);
        }

        @Test
        void vielleichtSpamImPosteingangWirdGeschuetztUndVerliertDenVerdacht() {
            Email verdacht = mail(34);
            verdacht.getEinordnung().setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH,
                    "VERDACHT_UNKLAR,PUNKTE_55", SpamPruefer.REGEL_VERSION, JETZT.minusDays(1),
                    EinordnungVerdacht.SPAM);
            Email unauffaellig = eingeordnet(35, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);
            given(emails.findAllByIdZumEinordnen(List.of(34L, 35L))).willReturn(List.of(verdacht, unauffaellig));

            assertThat(kern.schuetzeAlsBekanntenKontakt(List.of(34L, 35L))).isEqualTo(1);

            assertThat(verdacht.getEinordnung().getKategorie()).isEqualTo(EinordnungKategorie.POSTEINGANG);
            assertThat(verdacht.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.SCHUTZ);
            assertThat(verdacht.getEinordnung().hatVerdacht()).isFalse();
            assertThat(unauffaellig.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.AUTOMATISCH);
            verify(urteile).urteileStillFallsOhneUrteil(34L, JETZT);
            verify(urteile, never()).urteileStillFallsOhneUrteil(35L, JETZT);
        }

        @Test
        void ohneIdsNichts() {
            assertThat(kern.schuetzeAlsBekanntenKontakt(List.of())).isZero();

            verifyNoInteractions(emails, urteile);
        }
    }

    @Nested
    class Papierkorb {

        @Test
        void loeschenSetztNurDenZeitpunkt() {
            Email email = eingeordnet(30, EinordnungKategorie.SPAM, EinordnungQuelle.AUTOMATISCH);

            kern.loesche(email);

            assertThat(email.getDeletedAt()).isEqualTo(JETZT);
            assertThat(email.isSpam()).isTrue();
            verifyNoInteractions(urteile, ereignisse);
        }

        @Test
        void schonGeloeschteMailBehaeltIhrenZeitpunkt() {
            Email email = mail(31);
            email.setDeletedAt(JETZT.minusDays(3));

            kern.loesche(email);

            assertThat(email.getDeletedAt()).isEqualTo(JETZT.minusDays(3));
        }

        @Test
        void wiederherstellenAendertKategorieNichtUndUrteiltNicht() {
            Email email = eingeordnet(32, EinordnungKategorie.SPAM, EinordnungQuelle.AUTOMATISCH);
            email.setDeletedAt(JETZT.minusDays(1));

            kern.stelleWiederHer(email);

            assertThat(email.getDeletedAt()).isNull();
            assertThat(email.isSpam()).isTrue();
            verifyNoInteractions(urteile, ereignisse, sperrliste);
        }
    }

    @Nested
    class AbsenderSperren {

        @Test
        void sperrtVerschiebtNachSpamUndLoeschtNichts() {
            Email ausloeser = eingeordnet(40, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);
            Email aeltere = eingeordnet(41, EinordnungKategorie.NEWSLETTER, EinordnungQuelle.AUTOMATISCH);
            Email geschuetzt = eingeordnet(42, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.SCHUTZ);
            Email zugeordnet = eingeordnet(43, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);
            zugeordnet.assignToProjekt(new Projekt());
            Email unsichtbar = eingeordnet(44, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);
            given(sperrliste.existsByEmailAddress("max@mustermann.example")).willReturn(false);
            given(emails.findByFromAddressIgnoreCase("max@mustermann.example"))
                    .willReturn(List.of(ausloeser, aeltere, geschuetzt, zugeordnet, unsichtbar));
            given(urteile.findByEmailId(40L)).willReturn(Optional.empty());

            int verschoben = kern.sperreAbsender(ausloeser, m -> m != unsichtbar, NUTZER);

            assertThat(verschoben).isEqualTo(2);
            assertThat(ausloeser.isSpam()).isTrue();
            assertThat(ausloeser.getEinordnung().getQuelle()).isEqualTo(EinordnungQuelle.HAND);
            assertThat(aeltere.isSpam()).isTrue();
            assertThat(geschuetzt.isSpam()).isFalse();
            assertThat(zugeordnet.isSpam()).isFalse();
            assertThat(unsichtbar.isSpam()).isFalse();
            ArgumentCaptor<EmailBlacklistEntry> sperre = ArgumentCaptor.forClass(EmailBlacklistEntry.class);
            verify(sperrliste).save(sperre.capture());
            assertThat(sperre.getValue().getEmailAddress()).isEqualTo("max@mustermann.example");
            assertThat(gespeichertesUrteil().getEmail()).as("nur die Mail, an der gesperrt wurde").isSameAs(ausloeser);
            verify(emails, never()).delete(any());
            verify(emails, never()).deleteAll(any());
        }

        @Test
        void bestehendeSperreWirdNichtDoppeltEingetragen() {
            Email ausloeser = mail(50);
            ausloeser.setFromAddress("MAX@Mustermann.example");
            given(sperrliste.existsByEmailAddress("max@mustermann.example")).willReturn(true);
            given(emails.findByFromAddressIgnoreCase("max@mustermann.example")).willReturn(List.of(ausloeser));
            given(urteile.findByEmailId(50L)).willReturn(Optional.empty());

            int verschoben = kern.sperreAbsender(ausloeser, m -> true, NUTZER);

            assertThat(verschoben).isEqualTo(1);
            verify(sperrliste, never()).save(any());
        }

        @Test
        void geschuetzteAusloeserMailBleibtUndBekommtKeinUrteil() {
            Email ausloeser = eingeordnet(51, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.SCHUTZ);
            given(emails.findByFromAddressIgnoreCase("max@mustermann.example")).willReturn(List.of(ausloeser));

            int verschoben = kern.sperreAbsender(ausloeser, m -> true, NUTZER);

            assertThat(verschoben).isZero();
            assertThat(ausloeser.isSpam()).isFalse();
            verifyNoInteractions(urteile);
        }

        @Test
        void eigeneAusgangsmailsMitGleicherAdresseBleibenWoSieSind() {
            Email ausloeser = eingeordnet(52, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);
            Email gesendet = eingeordnet(53, EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH);
            gesendet.setDirection(EmailDirection.OUT);
            given(emails.findByFromAddressIgnoreCase("max@mustermann.example")).willReturn(List.of(ausloeser, gesendet));
            given(urteile.findByEmailId(52L)).willReturn(Optional.empty());

            int verschoben = kern.sperreAbsender(ausloeser, m -> true, NUTZER);

            assertThat(verschoben).isEqualTo(1);
            assertThat(gesendet.isSpam()).isFalse();
        }

        @Test
        void ausgehendeMailKannNichtGesperrtWerden() {
            Email ausloeser = mail(54);
            ausloeser.setDirection(EmailDirection.OUT);

            assertThatThrownBy(() -> kern.sperreAbsender(ausloeser, m -> true, NUTZER))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Eigene Adressen können nicht gesperrt werden.");
            verify(sperrliste, never()).save(any());
            verifyNoInteractions(emails, urteile, ereignisse);
        }

        @Test
        void adresseEinesEigenenPostfachsKannNichtGesperrtWerden() {
            Email ausloeser = mail(55);
            ausloeser.setFromAddress("Buero@Mustermann.example");
            given(eigeneAdressen.istEigene("buero@mustermann.example")).willReturn(true);

            assertThatThrownBy(() -> kern.sperreAbsender(ausloeser, m -> true, NUTZER))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Eigene Adressen können nicht gesperrt werden.");
            verify(sperrliste, never()).save(any());
            verifyNoInteractions(emails, urteile, ereignisse);
        }
    }
}
