package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.sql.DataSource;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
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
 * Datenübernahme von V468 auf echtem PostgreSQL: Bestehende Adressen der Lieferanten bekommen je
 * Lieferant eine Position ab 0 in der bisherigen Lesereihenfolge (ctid), doppelte Adressen stören
 * nicht, schon vergebene Positionen bleiben, ein zweiter Lauf ändert nichts.
 *
 * <p>Das Schema ist beim Start schon fertig migriert. Der Test erlaubt {@code position} wieder leer,
 * legt Altbestand ohne Position an und lässt nur V468 (Kopie in einem eigenen Ordner, eigene
 * Historientabelle) laufen. Aufgeräumt wird in jedem Fall.</p>
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetLieferantenEmailsReihenfolgeTest {

    private static final String V468 = "V468__lieferanten_emails_reihenfolge.sql";
    private static final String HISTORIE = "flyway_v468_reihenfolge_test";

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired
    DataSource dataSource;

    @TempDir
    Path ordner;

    @Test
    @DisplayName("V468 nummeriert Altbestand je Lieferant ab 0 in Lesereihenfolge, auch mit doppelten Adressen")
    void altbestandWirdDurchnummeriert() throws IOException {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Files.copy(Path.of("src", "main", "resources", "db", "postgresql", "migration", V468), ordner.resolve(V468));
        Long alt = null;
        Long teilweise = null;
        try {
            alt = lieferant(jdbc, "Muster Stahl KG V468-Test");
            teilweise = lieferant(jdbc, "Holz Beispiel V468-Test");
            jdbc.execute("ALTER TABLE lieferanten_emails ALTER COLUMN position DROP NOT NULL");
            for (String email : List.of("zentrale@muster.example", "max@muster.example", "zentrale@muster.example")) {
                jdbc.update("INSERT INTO lieferanten_emails (lieferanten_id, email, position) VALUES (?, ?, NULL)",
                        alt, email);
            }
            jdbc.update("INSERT INTO lieferanten_emails (lieferanten_id, email, position) VALUES (?, ?, 0)",
                    teilweise, "info@holz.example");
            jdbc.update("INSERT INTO lieferanten_emails (lieferanten_id, email, position) VALUES (?, ?, NULL)",
                    teilweise, "neu@holz.example");
            List<String> lesereihenfolge = jdbc.queryForList(
                    "SELECT email FROM lieferanten_emails WHERE lieferanten_id = ? ORDER BY ctid", String.class, alt);

            migriereV468();
            migriereV468();

            assertThat(jdbc.queryForList("SELECT email FROM lieferanten_emails WHERE lieferanten_id = ? "
                    + "ORDER BY position", String.class, alt)).isEqualTo(lesereihenfolge);
            assertThat(jdbc.queryForList("SELECT position FROM lieferanten_emails WHERE lieferanten_id = ? "
                    + "ORDER BY position", Integer.class, alt)).containsExactly(0, 1, 2);
            assertThat(jdbc.queryForList("SELECT email || '/' || position FROM lieferanten_emails "
                    + "WHERE lieferanten_id = ? ORDER BY position", String.class, teilweise))
                    .containsExactly("info@holz.example/0", "neu@holz.example/1");
            assertThat(jdbc.queryForObject("SELECT is_nullable FROM information_schema.columns "
                    + "WHERE table_schema = current_schema() AND table_name = 'lieferanten_emails' "
                    + "AND column_name = 'position'", String.class)).isEqualTo("NO");
        } finally {
            for (Long id : new Long[] { alt, teilweise }) {
                if (id != null) {
                    jdbc.update("DELETE FROM lieferanten_emails WHERE lieferanten_id = ?", id);
                    jdbc.update("DELETE FROM lieferanten WHERE id = ?", id);
                }
            }
            jdbc.execute("UPDATE lieferanten_emails SET position = 0 WHERE position IS NULL");
            jdbc.execute("ALTER TABLE lieferanten_emails ALTER COLUMN position SET NOT NULL");
            jdbc.execute("DROP TABLE IF EXISTS " + HISTORIE);
        }
    }

    private static Long lieferant(JdbcTemplate jdbc, String name) {
        return jdbc.queryForObject("INSERT INTO lieferanten (lieferantenname, vorauskasse) VALUES (?, false) "
                + "RETURNING id", Long.class, name);
    }

    /** Nur V468, mit eigener Historientabelle (jeder Aufruf führt sie erneut aus). */
    private void migriereV468() {
        new JdbcTemplate(dataSource).execute("DROP TABLE IF EXISTS " + HISTORIE);
        var ergebnis = Flyway.configure()
                .dataSource(dataSource)
                .locations("filesystem:" + ordner.toAbsolutePath())
                .table(HISTORIE)
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .load()
                .migrate();
        assertThat(ergebnis.migrationsExecuted).isEqualTo(1);
    }
}
