package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.KalenderEintrag;
import org.example.kalkulationsprogramm.domain.KalenderEintragArt;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageFristErledigung;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Mit echtem Commit: Wird die ausgehende Mail erst beim Flush in der Commit-Phase geschrieben, feuert der
 * AFTER_COMMIT-Empfänger trotzdem und erledigt den Rückmelde-Termin. Dummy-Daten: Max Mustermann.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ AnfrageFristErledigung.class, AnfrageFristErledigungCommitTest.Uhr.class })
class AnfrageFristErledigungCommitTest {

    @TestConfiguration
    static class Uhr {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-15T08:00:00Z"), ZoneId.of("Europe/Berlin"));
        }
    }

    @Autowired private AnfrageRepository anfrageRepository;
    @Autowired private EmailRepository emailRepository;
    @Autowired private KalenderEintragRepository kalenderRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    @AfterEach
    void aufraeumen() {
        kalenderRepository.deleteAll();
        emailRepository.deleteAll();
        anfrageRepository.deleteAll();
    }

    @Test
    void antwortBeimCommitFlush_erledigtDenTermin() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Long[] ids = tx.execute(status -> {
            Anfrage anfrage = new Anfrage();
            anfrage.setBauvorhaben("Carport");
            anfrage.setAnlegedatum(LocalDate.of(2026, 12, 14));
            anfrage = anfrageRepository.save(anfrage);
            KalenderEintrag frist = new KalenderEintrag();
            frist.setTitel("Rückmeldung: Max Mustermann – Carport");
            frist.setDatum(LocalDate.of(2026, 12, 18));
            frist.setGanztaegig(true);
            frist.setArt(KalenderEintragArt.ANFRAGE_FRIST);
            frist.setAnfrage(anfrage);
            frist = kalenderRepository.save(frist);
            Email mail = new Email();
            mail.setMessageId("<antwort-1@example.org>");
            mail.setSubject("Ihre Anfrage");
            mail.setFromAddress("max.mustermann@example.org");
            mail.setDirection(EmailDirection.IN);
            mail.setSentAt(LocalDateTime.of(2026, 12, 15, 8, 0));
            mail.assignToAnfrage(anfrage);
            mail = emailRepository.save(mail);
            return new Long[] { frist.getId(), mail.getId() };
        });
        assertThat(kalenderRepository.findById(ids[0]).orElseThrow().getErledigtAm()).isNull();

        // Nur geändert, nicht gespeichert: Hibernate schreibt erst beim Commit (Flush in der Commit-Phase).
        tx.executeWithoutResult(status -> emailRepository.findById(ids[1]).orElseThrow()
                .setDirection(EmailDirection.OUT));

        assertThat(kalenderRepository.findById(ids[0]).orElseThrow().getErledigtAm())
                .isEqualTo(LocalDateTime.of(2026, 12, 15, 9, 0));
    }
}
