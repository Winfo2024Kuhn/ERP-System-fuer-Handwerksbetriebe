package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterPosition;
import org.example.kalkulationsprogramm.dto.Position.PositionSpeichernDto;
import org.example.kalkulationsprogramm.service.PositionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;

/**
 * Zwei Admins gleichzeitig: Der zweite wartet in PostgreSQL auf den ersten und scheitert dann am Index oder am
 * Fremdschlüssel. Nur gegen PostgreSQL, H2 kennt den Index auf {@code lower(name)} nicht. Räumt selbst auf.
 */
@Timeout(60)
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@TestPropertySource(properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ FlywayStartSetupConfig.class, PositionService.class })
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetPositionGleichzeitigTest {

    @Autowired private PositionService service;
    @Autowired private EntityManager em;
    @Autowired private TransactionTemplate tx;
    private final String kennung = UUID.randomUUID().toString().substring(0, 8);

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry registry) {
        KompatibilitaetsDatenbank.eintragen(registry);
    }

    @AfterEach
    void aufraeumen() {
        tx.executeWithoutResult(s -> {
            em.createQuery("DELETE FROM Mitarbeiter m WHERE m.nachname = :k").setParameter("k", kennung).executeUpdate();
            em.createQuery("DELETE FROM MitarbeiterPosition p WHERE lower(p.name) LIKE :k").setParameter("k", "%" + kennung)
                    .executeUpdate();
        });
    }

    private MitarbeiterPosition neuePosition(String name) {
        MitarbeiterPosition p = new MitarbeiterPosition();
        p.setName(name + " " + kennung);
        em.persist(p);
        em.flush();
        return p;
    }

    /** Startet {@code zweiter}, während {@code erster} geschrieben, aber noch nicht abgeschlossen hat. */
    private Throwable waehrend(Runnable erster, Runnable zweiter) {
        CompletableFuture<Throwable> ergebnis = tx.execute(s -> {
            erster.run();
            CompletableFuture<Throwable> lauf = CompletableFuture.supplyAsync(() -> {
                try {
                    zweiter.run();
                    return null;
                } catch (RuntimeException e) {
                    return e;
                }
            });
            assertThatThrownBy(() -> lauf.get(500, TimeUnit.MILLISECONDS)).as("wartet auf den ersten")
                    .isInstanceOf(TimeoutException.class);
            return lauf;
        });
        return ergebnis.join();
    }

    private static void konflikt(Throwable fehler, String text) {
        assertThat(fehler).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(e.getReason()).contains(text);
        });
    }

    @Test
    @DisplayName("Dieselbe Position gleichzeitig angelegt oder umbenannt: „gibt es schon“")
    void gleicherName() {
        konflikt(waehrend(() -> neuePosition("Bauleiter"),
                () -> service.erstelle(new PositionSpeichernDto("bauleiter " + kennung, null))), "gibt es schon");
        Long buero = tx.execute(s -> neuePosition("Büro").getId());
        konflikt(waehrend(() -> neuePosition("Werkstatt"),
                () -> service.aendere(buero, new PositionSpeichernDto("werkstatt " + kennung, null))), "gibt es schon");
    }

    @Test
    @DisplayName("Position gelöscht, während sie jemand zuweist: bleibt, mit Meldung")
    void loeschenGegenZuweisen() {
        Long id = tx.execute(s -> neuePosition("Bauleiter").getId());
        konflikt(waehrend(() -> {
            Mitarbeiter max = new Mitarbeiter();
            max.setVorname("Max");
            max.setNachname(kennung);
            max.setPosition(em.find(MitarbeiterPosition.class, id));
            em.persist(max);
            em.flush();
        }, () -> service.loesche(id)), "kann nicht gelöscht werden");
        assertThat(tx.<MitarbeiterPosition>execute(s -> em.find(MitarbeiterPosition.class, id))).isNotNull();
    }
}
