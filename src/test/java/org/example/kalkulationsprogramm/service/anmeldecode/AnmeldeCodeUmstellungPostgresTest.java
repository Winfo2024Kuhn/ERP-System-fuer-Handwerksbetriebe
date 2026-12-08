package org.example.kalkulationsprogramm.service.anmeldecode;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.mail.MailSecretService;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Umstellung der Anmelde-Codes gegen echtes PostgreSQL: Ein Handy mit altem Klartext-Code (auch in
 * Großbuchstaben gespeichert) bleibt nach Migration V461 und dem Java-Lauf angemeldet – der Hash aus SQL
 * und der aus {@link AnmeldeCodeHash} stimmen überein. Läuft nur mit {@code -Dkompat.db.url=…}.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class AnmeldeCodeUmstellungPostgresTest {

    private static final String CODE = "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b";
    private static final String CODE_GROSS = "9A8B7C6D-5E4F-4A3B-8C2D-1E0F9A8B7C6D";
    private static final MailSecretService SCHLUESSEL = new MailSecretService("0123456789abcdef0123456789abcdef");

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
    JdbcTemplate jdbc;
    @Autowired
    PlatformTransactionManager transaktionen;
    @Autowired
    MitarbeiterRepository repository;

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM mitarbeiter WHERE nachname = 'Mustermann-Anmeldecode'");
    }

    /** Stand vor dem Update: Code im Klartext, noch kein Hash. */
    private Long alterStand(String vorname, String art, String loginToken) {
        return jdbc.queryForObject("""
                INSERT INTO mitarbeiter (vorname, nachname, aktiv, art, beschaeftigungsart, fuehrt_zeitkonto,
                                         ist_geschaeftsfuehrer, kinderlos, lohnart, keine_verkaufbaren_stunden, version, login_token)
                VALUES (?, 'Mustermann-Anmeldecode', true, ?, 'REGULAER', true, false, false, 'STUNDENLOHN', false, 0, ?)
                RETURNING id
                """, Long.class, vorname, art, loginToken);
    }

    private void migrationNochEinmal() {
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/postgresql/migration/V461__mitarbeiter_anmelde_code_hash.sql")).execute(jdbc.getDataSource());
    }

    private Map<String, Object> zeile(Long id) {
        return jdbc.queryForMap("SELECT login_token, anmelde_code_hash, anmelde_code_verschluesselt, system_kennung "
                + "FROM mitarbeiter WHERE id = ?", id);
    }

    @Test
    void altesHandyBleibtNachMigrationUndUmstellungAngemeldet() {
        Long max = alterStand("Max", "MENSCH", CODE);
        Long erika = alterStand("Erika", "MENSCH", CODE_GROSS);

        migrationNochEinmal();

        assertThat(zeile(max).get("anmelde_code_hash")).isEqualTo(AnmeldeCodeHash.von(CODE));
        assertThat(zeile(erika).get("anmelde_code_hash")).isEqualTo(AnmeldeCodeHash.von(CODE_GROSS));
        AnmeldeCodes codes = new AnmeldeCodes(repository, SCHLUESSEL);
        assertThat(codes.findeAktiven(CODE)).map(m -> m.getId()).contains(max);
        assertThat(codes.findeAktiven(CODE_GROSS.toLowerCase())).map(m -> m.getId()).contains(erika);

        new AnmeldeCodeUmstellung(repository, transaktionen, SCHLUESSEL).stelleUm();

        assertThat(zeile(max).get("login_token")).isNull();
        assertThat(zeile(erika).get("login_token")).isNull();
        assertThat(codes.zeige(max).code()).isEqualTo(CODE);
        assertThat(codes.zeige(erika).code()).isEqualTo(CODE_GROSS.toLowerCase());
        assertThat(codes.findeAktiven(CODE.toUpperCase())).map(m -> m.getId()).contains(max);
    }

    @Test
    void codesDieSichNurInGrossKleinschreibungUnterscheidenGeltenNachMigrationUndUmstellungNicht() {
        Long max = alterStand("Max", "MENSCH", CODE);
        Long erika = alterStand("Erika", "MENSCH", CODE.toUpperCase());

        migrationNochEinmal();
        new AnmeldeCodeUmstellung(repository, transaktionen, SCHLUESSEL).stelleUm();

        for (Long id : new Long[] { max, erika }) {
            assertThat(zeile(id).get("anmelde_code_hash")).isNull();
            assertThat(zeile(id).get("login_token")).isNull();
        }
        assertThat(new AnmeldeCodes(repository, SCHLUESSEL).findeAktiven(CODE)).isEmpty();
    }

    @Test
    void systemKennungZiehtUmUndMeldetNiemandenAn() {
        Long system = alterStand("System", "SYSTEM", "__TEST_SYSTEM__");

        migrationNochEinmal();
        migrationNochEinmal();

        assertThat(zeile(system).get("system_kennung")).isEqualTo("__TEST_SYSTEM__");
        assertThat(zeile(system).get("login_token")).isNull();
        assertThat(zeile(system).get("anmelde_code_hash")).isNull();
        assertThat(repository.findBySystemKennung("__TEST_SYSTEM__")).map(m -> m.getId()).contains(system);
        assertThat(new AnmeldeCodes(repository, SCHLUESSEL).findeAktiven("__TEST_SYSTEM__")).isEmpty();
    }

    @Test
    void funnelSystemMitarbeiterHatNachDerMigrationSeineKennung() {
        assertThat(repository.findBySystemKennung("__SYSTEM_FUNNEL__")).isPresent();
    }
}
