package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Set;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Glocken-Zähler für Spam/Newsletter gegen echtes PostgreSQL: die JPQL-Abfrage mit Wahrheitswert-
 * und Listen-Parametern läuft in allen Kombinationen (Benutzer/gemeinsam, Admin/eingeschränkt/kein
 * Postfach). Läuft nur mit {@code -Dkompat.db.url=…}. Nur Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class MailGlockenAbfragenPostgresTest {

    private static final String MARKE = "@glocke-pg.example>";

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired MailGlockenAbfragen abfragen;
    @Autowired EmailRepository emails;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM email WHERE message_id LIKE ?", "%" + MARKE);
    }

    @Test
    void alleKombinationenLaufenUndZaehlen() {
        Email spam = new Email();
        spam.setMessageId("<spam" + MARKE);
        spam.setFromAddress("werbung@spam.example");
        spam.setDirection(EmailDirection.IN);
        spam.setSentAt(LocalDateTime.of(2026, 12, 1, 8, 0));
        EinordnungTestHilfe.setzeKategorie(spam, EinordnungKategorie.SPAM);
        emails.saveAndFlush(spam);

        long gemeinsamAlles = abfragen.ungelesene(EinordnungKategorie.SPAM, null, null, 3).anzahl();
        assertThat(gemeinsamAlles).isGreaterThanOrEqualTo(1);
        assertThat(abfragen.ungelesene(EinordnungKategorie.SPAM, 999_999L, Set.of(), 3).juengste())
                .extracting(Email::getMessageId).contains("<spam" + MARKE);
        assertThat(abfragen.ungelesene(EinordnungKategorie.SPAM, 999_999L, Set.of(1L, 2L), 3).anzahl())
                .isGreaterThanOrEqualTo(1);
        assertThat(abfragen.alleUngelesenen(EinordnungKategorie.SPAM, null, null))
                .extracting(Email::getMessageId).contains("<spam" + MARKE);
    }
}
