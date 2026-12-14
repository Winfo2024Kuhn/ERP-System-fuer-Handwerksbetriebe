package org.example.kalkulationsprogramm.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.LieferantAnsprechpartner;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent.EntityType;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.EmailAttachmentProcessingService;
import org.example.kalkulationsprogramm.service.EigeneMailDomains;
import org.example.kalkulationsprogramm.service.EmailAutoAssignmentService;
import org.example.kalkulationsprogramm.service.LieferantEmailResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import jakarta.persistence.EntityManager;

/**
 * Rückwirkende Zuordnung alter Mails, wenn ein Ansprechpartner mit E-Mail angelegt wird – gegen eine
 * echte (H2-)Datenbank mit der echten Mail-Zuordnung ({@link LieferantEmailResolver}). Der Listener
 * wird direkt aufgerufen (im Betrieb asynchron nach dem Commit); die Anhang-Verarbeitung ist ein Mock.
 * Alle Firmen und Personen sind Dummy-Daten.
 */
@DataJpaTest
@Import({ LieferantEmailResolver.class, EigeneMailDomains.class })
class LieferantBackfillIntegrationTest {

    @Autowired private LieferantenRepository lieferanten;
    @Autowired private LieferantAnsprechpartnerRepository ansprechpartner;
    @Autowired private EmailRepository emails;
    @Autowired private KundeRepository kunden;
    @Autowired private AnfrageRepository anfragen;
    @Autowired private ProjektRepository projekte;
    @Autowired private LieferantEmailResolver resolver;
    @Autowired private EntityManager em;

    private final EmailAttachmentProcessingService anhaenge = mock(EmailAttachmentProcessingService.class);
    private EmailBackfillEventListener listener;
    private int naechsteId;

    @BeforeEach
    void setUp() {
        listener = new EmailBackfillEventListener(kunden, lieferanten, anfragen, projekte, emails,
                mock(EmailAutoAssignmentService.class), resolver,
                new org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung(emails, anhaenge, resolver));
    }

    @Test
    @DisplayName("Ansprechpartner mit zweiter Domain angelegt: alte Rechnungs-Mail von dort wird zugeordnet und eingelesen")
    void zweiteDomainOrdnetAlteRechnungZu() {
        Lieferanten musterstahl = lieferant("Musterstahl GmbH", "info@musterstahl.example");
        Email rechnung = eingang("buchhaltung@musterstahl-handel.example", "Rechnung 4711", true);
        rechnung.addAttachment(pdf("Rechnung-4711.pdf"));
        emails.save(rechnung);

        legeAnsprechpartnerAn(musterstahl, "max@musterstahl-handel.example");
        backfill(musterstahl, "max@musterstahl-handel.example");

        Email geladen = emails.findById(rechnung.getId()).orElseThrow();
        assertThat(geladen.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.LIEFERANT);
        assertThat(geladen.getLieferant().getId()).isEqualTo(musterstahl.getId());
        assertThat(geladen.isPotentialInquiry()).isFalse();
        verify(anhaenge, atLeastOnce()).processLieferantAttachments(argThat(m -> m.getId().equals(rechnung.getId())));
    }

    @Test
    @DisplayName("Domain gehört zwei Lieferanten: nur Mails der genauen Adresse, keine anderen von der Domain")
    void mehrdeutigeDomainOrdnetNichtsZu() {
        Lieferanten musterstahl = lieferant("Musterstahl GmbH", "info@musterstahl.example");
        Lieferanten handel = lieferant("Muster Handel KG", "info@muster-handel.example");
        legeAnsprechpartnerAn(handel, "verkauf@musterstahl-handel.example");
        Email vonMax = emails.save(eingang("max@musterstahl-handel.example", "Lieferschein", false));
        Email vonAnderem = emails.save(eingang("buchhaltung@musterstahl-handel.example", "Rechnung", false));

        legeAnsprechpartnerAn(musterstahl, "max@musterstahl-handel.example");
        backfill(musterstahl, "max@musterstahl-handel.example");

        assertThat(emails.findById(vonMax.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.LIEFERANT);
        assertThat(emails.findById(vonAnderem.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.KEINE);
        verify(anhaenge, never()).processLieferantAttachments(argThat(m -> m.getId().equals(vonAnderem.getId())));
    }

    @Test
    @DisplayName("Freemail-Adresse des Ansprechpartners: nur Mails genau dieser Adresse")
    void freemailNurGenaueAdresse() {
        Lieferanten musterstahl = lieferant("Musterstahl GmbH", "info@musterstahl.example");
        Email vonMax = emails.save(eingang("max.mustermann@gmx.de", "Angebot", false));
        Email vonErika = emails.save(eingang("erika.musterfrau@gmx.de", "Anfrage Terrasse", true));

        legeAnsprechpartnerAn(musterstahl, "max.mustermann@gmx.de");
        backfill(musterstahl, "max.mustermann@gmx.de");

        assertThat(emails.findById(vonMax.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.LIEFERANT);
        Email erika = emails.findById(vonErika.getId()).orElseThrow();
        assertThat(erika.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.KEINE);
        assertThat(erika.isPotentialInquiry()).isTrue();
    }

    @Test
    @DisplayName("Handelsvertreter: nur Mails seiner genauen Adresse, nie andere von seiner Domain")
    void vertreterNurGenaueAdresse() {
        Lieferanten musterstahl = lieferant("Musterstahl GmbH", "info@musterstahl.example");
        Email vonMax = emails.save(eingang("max@vertretung-muster.example", "Preisliste", false));
        Email vonKollegin = emails.save(eingang("erika@vertretung-muster.example", "Angebot", false));

        legeAnsprechpartnerAn(musterstahl, "max@vertretung-muster.example", "Handelsvertreter");
        backfill(musterstahl, "max@vertretung-muster.example");

        assertThat(emails.findById(vonMax.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.LIEFERANT);
        assertThat(emails.findById(vonKollegin.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.KEINE);
    }

    @Test
    @DisplayName("Mail wird während des Laufs anderweitig geändert: Papierkorb bleibt in Ruhe, gelesen/Stern bleiben erhalten")
    void aenderungenWaehrendDesLaufsGehenNichtVerloren() {
        Lieferanten musterstahl = lieferant("Musterstahl GmbH", "info@musterstahl.example");
        Email inDenPapierkorb = emails.save(eingang("verkauf@musterstahl-handel.example", "Angebot", false));
        Email gelesenMitStern = emails.save(eingang("versand@musterstahl-handel.example", "Lieferschein", false));
        Email rechnung = eingang("buchhaltung@musterstahl-handel.example", "Rechnung 4712", false);
        rechnung.addAttachment(pdf("Rechnung-4712.pdf"));
        emails.save(rechnung); // neueste Mail, wird zuerst bearbeitet
        AtomicBoolean einmal = new AtomicBoolean();
        doAnswer(aufruf -> {
            if (einmal.compareAndSet(false, true)) {
                // Der Nutzer arbeitet parallel im Postfach, während die KI den Anhang liest
                em.createQuery("UPDATE Email e SET e.deletedAt = CURRENT_TIMESTAMP WHERE e.id = :id")
                        .setParameter("id", inDenPapierkorb.getId()).executeUpdate();
                em.createQuery("UPDATE Email e SET e.isRead = true, e.isStarred = true WHERE e.id = :id")
                        .setParameter("id", gelesenMitStern.getId()).executeUpdate();
            }
            return 0;
        }).when(anhaenge).processLieferantAttachments(any());

        legeAnsprechpartnerAn(musterstahl, "max@musterstahl-handel.example");
        backfill(musterstahl, "max@musterstahl-handel.example");

        assertThat(emails.findById(rechnung.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.LIEFERANT);
        Email papierkorb = emails.findById(inDenPapierkorb.getId()).orElseThrow();
        assertThat(papierkorb.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.KEINE);
        assertThat(papierkorb.getDeletedAt()).isNotNull();
        Email stern = emails.findById(gelesenMitStern.getId()).orElseThrow();
        assertThat(stern.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.LIEFERANT);
        assertThat(stern.isRead()).isTrue();
        assertThat(stern.isStarred()).isTrue();
    }

    private void backfill(Lieferanten lieferant, String adresse) {
        em.flush();
        listener.handleEmailAddressChanged(EmailAddressChangedEvent.forAddressChange(EntityType.LIEFERANT,
                lieferant.getId(), List.of(adresse), List.of(adresse)));
        em.flush();
        em.clear();
    }

    private Lieferanten lieferant(String name, String adresse) {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname(name);
        l.setIstAktiv(true);
        l.setKundenEmails(new ArrayList<>(List.of(adresse)));
        return lieferanten.save(l);
    }

    private void legeAnsprechpartnerAn(Lieferanten lieferant, String adresse) {
        legeAnsprechpartnerAn(lieferant, adresse, "Innendienst");
    }

    private void legeAnsprechpartnerAn(Lieferanten lieferant, String adresse, String aufgabe) {
        LieferantAnsprechpartner a = new LieferantAnsprechpartner();
        a.setAufgabe(aufgabe);
        a.setLieferant(lieferant);
        a.setVorname("Max");
        a.setNachname("Mustermann");
        a.setEmail(adresse);
        ansprechpartner.save(a);
    }

    private Email eingang(String von, String betreff, boolean anfrageVerdacht) {
        Email email = new Email();
        email.setMessageId("<backfill-" + (++naechsteId) + "@example.com>");
        email.setDirection(EmailDirection.IN);
        email.setFromAddress(von);
        email.extractSenderDomain();
        email.setRecipient("info@musterbetrieb.example");
        email.setSubject(betreff);
        email.setSentAt(LocalDateTime.of(2026, 9, 1, 8, 0).plusHours(naechsteId));
        email.setPotentialInquiry(anfrageVerdacht);
        return email;
    }

    private static EmailAttachment pdf(String name) {
        EmailAttachment a = new EmailAttachment();
        a.setOriginalFilename(name);
        a.setMimeType("application/pdf");
        a.setAiProcessed(false);
        return a;
    }
}
