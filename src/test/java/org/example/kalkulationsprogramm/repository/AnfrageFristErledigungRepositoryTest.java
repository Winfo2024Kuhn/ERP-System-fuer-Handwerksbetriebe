package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageVielleichtBeantwortet;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.KalenderEintrag;
import org.example.kalkulationsprogramm.domain.KalenderEintragArt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import jakarta.persistence.EntityManager;

/**
 * Rückmelde-Termin zu Website-Anfragen wird erledigt, sobald die Anfrage beantwortet ist – nach demselben
 * Kriterium wie die Glocke ({@link AnfrageRepository#UNBEANTWORTET}). Dummy-Daten: Max Mustermann.
 */
@DataJpaTest
@RecordApplicationEvents
class AnfrageFristErledigungRepositoryTest {

    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 12, 15, 9, 0);

    @Autowired private AnfrageRepository anfrageRepository;
    @Autowired private EmailRepository emailRepository;
    @Autowired private KalenderEintragRepository kalenderRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private ApplicationEvents events;

    @Test
    void echteAntwortMail_erledigtDenRueckmeldeTermin_eingangsbestaetigungNicht() {
        Anfrage nurBestaetigung = anfrage("Carport");
        KalenderEintrag fristOffen = frist(nurBestaetigung);
        mail(nurBestaetigung, true);
        Anfrage beantwortet = anfrage("Geländer");
        KalenderEintrag fristBeantwortet = frist(beantwortet);
        KalenderEintrag normalerTermin = termin(beantwortet);
        mail(beantwortet, false);
        entityManager.flush();

        assertThat(kalenderRepository.erledigeBeantworteteFristen(nurBestaetigung.getId(), JETZT)).isZero();
        assertThat(kalenderRepository.erledigeBeantworteteFristen(beantwortet.getId(), JETZT)).isEqualTo(1);
        entityManager.clear();

        assertThat(kalenderRepository.findById(fristOffen.getId()).orElseThrow().getErledigtAm()).isNull();
        assertThat(kalenderRepository.findById(fristBeantwortet.getId()).orElseThrow().getErledigtAm()).isEqualTo(JETZT);
        assertThat(kalenderRepository.findById(normalerTermin.getId()).orElseThrow().getErledigtAm()).isNull();
    }

    @Test
    void abgeschlosseneAnfrage_erledigtDenTermin_einmalErledigtBleibtDerZeitpunkt() {
        Anfrage anfrage = anfrage("Tor");
        KalenderEintrag frist = frist(anfrage);
        anfrage.setAbgeschlossen(true);
        entityManager.flush();

        assertThat(kalenderRepository.erledigeBeantworteteFristen(anfrage.getId(), JETZT)).isEqualTo(1);
        assertThat(kalenderRepository.erledigeBeantworteteFristen(anfrage.getId(), JETZT.plusDays(1))).isZero();
        entityManager.clear();
        assertThat(kalenderRepository.findById(frist.getId()).orElseThrow().getErledigtAm()).isEqualTo(JETZT);
    }

    @Test
    void ausgehendeMailUndAbschluss_meldenDieAnfrage_eingehendeMailNicht() {
        Anfrage anfrage = anfrage("Vordach");
        entityManager.flush();
        mail(anfrage, EmailDirection.IN, false);
        mail(anfrage, EmailDirection.OUT, true); // automatische Eingangsbestätigung beantwortet nichts
        entityManager.flush();
        assertThat(events.stream(AnfrageVielleichtBeantwortet.class)).isEmpty();

        mail(anfrage, EmailDirection.OUT, false);
        entityManager.flush();
        assertThat(events.stream(AnfrageVielleichtBeantwortet.class))
                .extracting(AnfrageVielleichtBeantwortet::anfrageId).containsOnly(anfrage.getId());

        events.clear();
        anfrage.setAbgeschlossen(true);
        entityManager.flush();
        assertThat(events.stream(AnfrageVielleichtBeantwortet.class))
                .extracting(AnfrageVielleichtBeantwortet::anfrageId).containsOnly(anfrage.getId());
    }

    @Test
    void datenschutz_rueckmeldeTerminVerliertKlarnamen_handterminBleibtUnveraendert() {
        org.example.kalkulationsprogramm.domain.Kunde kunde = new org.example.kalkulationsprogramm.domain.Kunde();
        kunde.setKundennummer("K-7");
        kunde.setName("Max Mustermann");
        entityManager.persist(kunde);
        Anfrage anfrage = anfrage("Carport");
        KalenderEintrag frist = frist(anfrage);
        frist.setKunde(kunde);
        KalenderEintrag handtermin = termin(anfrage);
        handtermin.setKunde(kunde);
        handtermin.setTitel("Aufmaß bei Max Mustermann");
        entityManager.flush();

        assertThat(kalenderRepository.neutralisiereRueckmeldeTermine(kunde.getId())).isEqualTo(1);
        entityManager.clear();

        KalenderEintrag neutral = kalenderRepository.findById(frist.getId()).orElseThrow();
        assertThat(neutral.getTitel()).isEqualTo("Rückmeldung: Website-Anfrage");
        assertThat(neutral.getBeschreibung()).isNull();
        assertThat(kalenderRepository.findById(handtermin.getId()).orElseThrow().getTitel())
                .isEqualTo("Aufmaß bei Max Mustermann");
    }

    private Anfrage anfrage(String bauvorhaben) {
        Anfrage a = new Anfrage();
        a.setBauvorhaben(bauvorhaben);
        a.setAnlegedatum(LocalDate.of(2026, 12, 14));
        return anfrageRepository.save(a);
    }

    private KalenderEintrag frist(Anfrage anfrage) {
        KalenderEintrag e = termin(anfrage, KalenderEintragArt.ANFRAGE_FRIST);
        return e;
    }

    private KalenderEintrag termin(Anfrage anfrage) {
        return termin(anfrage, KalenderEintragArt.TERMIN);
    }

    private KalenderEintrag termin(Anfrage anfrage, KalenderEintragArt art) {
        KalenderEintrag e = new KalenderEintrag();
        e.setTitel("Rückmeldung: Max Mustermann");
        e.setDatum(LocalDate.of(2026, 12, 18));
        e.setGanztaegig(true);
        e.setArt(art);
        e.setAnfrage(anfrage);
        return kalenderRepository.save(e);
    }

    private void mail(Anfrage anfrage, boolean automatischeBestaetigung) {
        mail(anfrage, EmailDirection.OUT, automatischeBestaetigung);
    }

    private void mail(Anfrage anfrage, EmailDirection richtung, boolean automatischeBestaetigung) {
        Email e = new Email();
        e.setMessageId("<" + System.nanoTime() + "@example.org>");
        e.setSubject("Ihre Anfrage");
        e.setFromAddress("max.mustermann@example.org");
        e.setDirection(richtung);
        e.setAutomatischeBestaetigung(automatischeBestaetigung);
        e.setSentAt(LocalDateTime.of(2026, 12, 15, 8, 0));
        e.assignToAnfrage(anfrage);
        emailRepository.save(e);
    }
}
