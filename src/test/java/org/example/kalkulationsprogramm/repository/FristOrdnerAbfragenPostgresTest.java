package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailOrdner;
import org.example.kalkulationsprogramm.repository.FristOrdnerAbfragen.Leser;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungQuelle;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spam, Newsletter und Papierkorb mit 30-Tage-Frist gegen echtes PostgreSQL (Issue #386): Die
 * JPQL-Abfragen mit Wahrheitswert- und Listen-Parametern laufen in allen Kombinationen, die Suche
 * findet ausgeblendete Mails weiter, und V466 lässt sich ein zweites Mal einspielen. Läuft nur mit
 * {@code -Dkompat.db.url=…}. Nur Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ FlywayStartSetupConfig.class, FristOrdnerAbfragen.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class FristOrdnerAbfragenPostgresTest {

    private static final String MARKE = "@frist-pg.example>";
    private static final String STICHWORT = "fristkontrollexq";
    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 12, 13, 10, 0);
    private static final LocalDateTime AB = JETZT.minusDays(30);

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired FristOrdnerAbfragen abfragen;
    @Autowired EmailRepository emails;
    @Autowired EmailSucheRepository suche;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM email WHERE message_id LIKE ?", "%" + MARKE);
    }

    private Email spam(String name, LocalDateTime eingeordnetAm) {
        Email e = new Email();
        e.setMessageId("<" + name + MARKE);
        e.setFromAddress("werbung@spam.example");
        e.setSubject("Angebot " + STICHWORT + " " + name);
        e.setDirection(EmailDirection.IN);
        e.setSentAt(eingeordnetAm);
        EinordnungTestHilfe.setzeKategorie(e, EinordnungKategorie.SPAM, EinordnungQuelle.AUTOMATISCH, eingeordnetAm);
        return emails.saveAndFlush(e);
    }

    @Test
    void alleKombinationenLaufenUndZaehlen() {
        Email frisch = spam("frisch", JETZT.minusDays(2));
        Email geloescht = spam("geloescht", JETZT.minusDays(3));
        geloescht.setDeletedAt(JETZT.minusDays(1));
        emails.saveAndFlush(geloescht);

        for (Leser leser : List.of(new Leser(null, null), new Leser(999_999L, null),
                new Leser(999_999L, Set.of()), new Leser(null, Set.of(1L, 2L)))) {
            for (boolean nurUngelesen : List.of(false, true)) {
                for (EmailOrdner ordner : List.of(EmailOrdner.SPAM, EmailOrdner.NEWSLETTER, EmailOrdner.TRASH)) {
                    assertThat(abfragen.seite(ordner, AB, leser, nurUngelesen, 0, 200)).isNotNull();
                    assertThat(abfragen.zaehle(ordner, AB, leser, nurUngelesen)).isNotNegative();
                }
            }
            assertThat(abfragen.alleUngelesenen(EmailOrdner.SPAM, AB, leser)).isNotNull();
        }
        Leser admin = new Leser(null, null);
        assertThat(abfragen.seite(EmailOrdner.SPAM, AB, admin, true, 0, 200))
                .extracting(Email::getId).contains(frisch.getId()).doesNotContain(geloescht.getId());
        assertThat(abfragen.seite(EmailOrdner.TRASH, AB, admin, false, 0, 200))
                .extracting(Email::getId).contains(geloescht.getId());
    }

    @Test
    void ausgeblendeterSpamBleibtFuerDieSucheAuffindbar() {
        Email alt = spam("alt", JETZT.minusDays(60));
        Email frisch = spam("frisch", JETZT.minusDays(2));
        Leser admin = new Leser(null, null);

        assertThat(abfragen.seite(EmailOrdner.SPAM, AB, admin, false, 0, 200))
                .extracting(Email::getId).contains(frisch.getId()).doesNotContain(alt.getId());
        List<String> woerter = org.example.kalkulationsprogramm.util.suche.EmailSuchNormalisierung
                .suchwoerter(STICHWORT).stream()
                .map(w -> "%" + org.example.kalkulationsprogramm.util.LikeMuster.escape(w) + "%")
                .toList();
        List<Long> treffer = suche.sucheIds(new EmailSuchAbfrage(woerter, EmailOrdner.SPAM, null, Set.of(), 0, 50));
        assertThat(treffer).contains(alt.getId(), frisch.getId());
        assertThat(emails.findById(alt.getId())).as("ausgeblendet, nicht gelöscht").isPresent();
    }

    @Test
    void migrationV466LaeuftEinZweitesMalUndLegtDieIndizesAn() {
        new ResourceDatabasePopulator(
                new ClassPathResource("db/postgresql/migration/V466__email_ordner_frist_indizes.sql"))
                .execute(jdbc.getDataSource());

        assertThat(index("idx_email_kategorie_eingeordnet")).isTrue();
        assertThat(index("idx_email_papierkorb_seit")).isTrue();
        assertThat(index("idx_email_einordnung_spam_offen")).as("durch den neuen Index ersetzt").isFalse();
        assertThat(index("idx_email_einordnung_newsletter_offen")).as("durch den neuen Index ersetzt").isFalse();
    }

    private boolean index(String name) {
        Long anzahl = jdbc.queryForObject(
                "SELECT count(*) FROM pg_indexes WHERE schemaname = current_schema() AND indexname = ?",
                Long.class, name);
        return anzahl != null && anzahl > 0;
    }
}
