package org.example.kalkulationsprogramm.service.anfragezugang;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;

/**
 * Jeder Schritt steht sofort in der Datenbank: Nur so übersteht eine wartende Mail den Neustart, und ein begonnener
 * Versuch läuft nicht gleich noch einmal. Nur mit {@code -Dkompat.db.url} (Wegwerf-PostgreSQL), nur Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ FlywayStartSetupConfig.class, WartendeZugangMails.class, WartendeZugangMailsPostgresTest.Uhr.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class WartendeZugangMailsPostgresTest {

    @TestConfiguration
    static class Uhr {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> System.getProperty("kompat.db.url"));
        r.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        r.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        r.add("spring.flyway.locations", () -> "classpath:db/postgresql/migration");
        r.add("spring.datasource.hikari.connection-init-sql", () -> "SET client_encoding TO 'UTF8'");
        r.add("spring.datasource.hikari.maximum-pool-size", () -> "3");
        r.add("spring.datasource.hikari.minimum-idle", () -> "0");
        r.add("spring.datasource.username", () -> System.getProperty("kompat.db.user", "kompat"));
        r.add("spring.datasource.password", () -> System.getProperty("kompat.db.pass", "kompat"));
    }

    @Autowired
    WartendeZugangMails wartende;
    @Autowired
    EntityManager em;
    @Autowired
    PlatformTransactionManager tm;
    @Autowired
    JdbcTemplate jdbc;

    private final Kunde kunde = new Kunde();
    private final Anfrage anfrage = new Anfrage();
    private final Mitarbeiter mitarbeiter = new Mitarbeiter();

    @BeforeEach
    void setUp() {
        kunde.setKundennummer("KOMPAT-484-W");
        kunde.setName("Max Mustermann");
        mitarbeiter.setVorname("Erika");
        mitarbeiter.setNachname("Musterfrau");
        anfrage.setKunde(kunde);
        anfrage.setBauvorhaben("Demo-Zugang");
        anfrage.setAnlegedatum(LocalDate.of(2026, 12, 28));
        new TransactionTemplate(tm).executeWithoutResult(status -> {
            em.persist(kunde);
            em.persist(mitarbeiter);
            em.persist(anfrage);
        });
    }

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM anfrage WHERE id = ?", anfrage.getId());
        jdbc.update("DELETE FROM mitarbeiter WHERE id = ?", mitarbeiter.getId());
        jdbc.update("DELETE FROM kunde WHERE id = ?", kunde.getId());
    }

    private void merke(String betreff, Duration verzoegerung) {
        wartende.merke(anfrage.getId(), mitarbeiter.getId(),
                new AnfrageMailVersand.Mail("max@example.com", betreff, "<p>Hallo</p>"), verzoegerung);
    }

    private Long faellig() {
        return wartende.faellige().stream().filter(mail -> mail.getAnfrageId().equals(anfrage.getId()))
                .map(mail -> mail.getId()).findFirst().orElse(null);
    }

    @Test
    void begonnenerVersuchIstNichtGleichWiederFaellig() {
        merke("Alt", Duration.ofMinutes(5));
        assertThat(faellig()).isNull();
        Long alteId = jdbc.queryForObject("SELECT id FROM anfrage_zugang_mail WHERE anfrage_id = ?", Long.class,
                anfrage.getId());
        merke("Neu", Duration.ZERO);
        Long id = faellig();
        assertThat(id).isNotNull().isNotEqualTo(alteId);

        var versuch = wartende.beginneVersuch(id).orElseThrow();

        assertThat(versuch.mail().getBetreff()).isEqualTo("Neu");
        assertThat(faellig()).isNull();
        assertThat(wartende.beginneVersuch(id)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT versuche FROM anfrage_zugang_mail WHERE anfrage_id = ?", Integer.class,
                anfrage.getId())).isEqualTo(1);
        assertThat(wartende.geplant(anfrage.getId())).containsOnlyKeys("max@example.com");
        wartende.loesche(versuch.mail());
        assertThat(wartende.geplant(anfrage.getId())).isEmpty();
    }

    @Test
    void nachDemEntziehenBeginntKeinVersuchMehr() {
        merke("Zugang", Duration.ZERO);
        Long id = faellig();

        wartende.loescheAlleAn("MAX@example.com");

        assertThat(wartende.beginneVersuch(id)).isEmpty();
    }
}
