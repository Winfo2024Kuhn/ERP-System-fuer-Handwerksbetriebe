package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Duration;
import java.util.List;

import javax.sql.DataSource;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sperr-Abfragen der Einordnungs-Läufe gegen echtes PostgreSQL: Sie laufen, sperren die Zeile und
 * warten auf eine fremde Sperre höchstens rund 5 Sekunden ({@link EmailRepository#SPERRE_WARTEN_MS}),
 * dann scheitern sie mit {@link PessimisticLockingFailureException} – nie unbegrenzt. Läuft nur mit
 * {@code -Dkompat.db.url=…}. Nur Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class EinordnungSperrePostgresTest {

    private static final String MARKE = "@sperre-pg.example>";

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired EmailRepository emails;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired PlatformTransactionManager transaktionen;

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM email WHERE message_id LIKE ?", "%" + MARKE);
    }

    private Email mail(String name) {
        Email e = new Email();
        e.setMessageId("<" + name + MARKE);
        e.setFromAddress("max.mustermann@example.com");
        e.setDirection(EmailDirection.IN);
        return emails.saveAndFlush(e);
    }

    @Test
    void ohneFremdeSperreLaufenBeideAbfragen() {
        Email a = mail("a");
        Email b = mail("b");
        TransactionTemplate tx = new TransactionTemplate(transaktionen);

        java.util.Optional<Email> einzeln = tx.execute(s -> emails.findByIdZumEinordnen(a.getId()));
        List<Email> seite = tx.execute(s -> emails.findAllByIdZumEinordnen(List.of(b.getId(), a.getId())));

        assertThat(einzeln).isPresent();
        assertThat(seite).extracting(Email::getId).containsExactly(a.getId(), b.getId());
    }

    @Test
    void fremdeSperreFuehrtNachRundFuenfSekundenZumAbbruch() throws Exception {
        Email gesperrt = mail("gesperrt");
        TransactionTemplate tx = new TransactionTemplate(transaktionen);
        try (Connection fremd = dataSource.getConnection()) {
            fremd.setAutoCommit(false);
            try (PreparedStatement sperre = fremd.prepareStatement("SELECT id FROM email WHERE id = ? FOR UPDATE")) {
                sperre.setLong(1, gesperrt.getId());
                sperre.executeQuery().close();
            }
            try {
                for (Runnable abfrage : List.<Runnable>of(
                        () -> tx.execute(s -> emails.findByIdZumEinordnen(gesperrt.getId())),
                        () -> tx.execute(s -> emails.findAllByIdZumEinordnen(List.of(gesperrt.getId()))))) {
                    long start = System.nanoTime();
                    assertTimeoutPreemptively(Duration.ofSeconds(30), () ->
                            assertThatThrownBy(abfrage::run).isInstanceOf(PessimisticLockingFailureException.class));
                    assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThan(Duration.ofSeconds(3));
                }
            } finally {
                fremd.rollback();
            }
        }
    }
}
