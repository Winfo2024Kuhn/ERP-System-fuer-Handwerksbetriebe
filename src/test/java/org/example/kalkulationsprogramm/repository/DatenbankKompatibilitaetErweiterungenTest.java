package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.example.kalkulationsprogramm.config.ErweiterungMigrationen;
import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
 * Migrationen von Erweiterungen auf dem fertigen Schema des Programms (Basis + alle Migrationen).
 * Die Testordner liegen unter {@code db/erweiterungen-test}, damit sie in keinem anderen Test
 * mitlaufen. Nach jedem Test ist die Datenbank wieder wie vorher.
 *
 * <p>Der Name {@code testerweiterung} ist dafuer reserviert (docs/ERWEITERUNGEN.md). Nur dessen Tabellen
 * werden geprueft und geloescht: Im Bau fuer einen Betrieb liegen echte Erweiterungen daneben.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetErweiterungenTest {

    private static final String CORE_HISTORIE = "SELECT * FROM flyway_schema_history ORDER BY installed_rank";

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired
    DataSource dataSource;

    private JdbcTemplate jdbc;
    private List<Map<String, Object>> coreVorher;

    @BeforeEach
    void vorher() {
        jdbc = new JdbcTemplate(dataSource);
        aufraeumen();
        coreVorher = jdbc.queryForList(CORE_HISTORIE);
    }

    @AfterEach
    void coreUnberuehrtUndAufraeumen() {
        List<Map<String, Object>> coreNachher = jdbc.queryForList(CORE_HISTORIE);
        aufraeumen();
        assertThat(coreNachher).as("Historie des Programms").isNotEmpty().isEqualTo(coreVorher);
    }

    private void aufraeumen() {
        for (String tabelle : testTabellen()) {
            // Name stammt aus information_schema, nicht aus einer Eingabe
            jdbc.execute("DROP TABLE \"" + tabelle + "\" CASCADE");
        }
    }

    private List<String> testTabellen() {
        return jdbc.queryForList("SELECT table_name FROM information_schema.tables "
                + "WHERE table_schema = current_schema() "
                + "AND (table_name LIKE 'erw\\_testerweiterung%' "
                + "OR table_name LIKE 'flyway\\_erweiterung\\_testerweiterung%') "
                + "ORDER BY table_name", String.class);
    }

    private void migriere(String testfall) {
        new ErweiterungMigrationen("db/erweiterungen-test/" + testfall).migriere(dataSource);
    }

    private List<String> historie(String tabelle) {
        return jdbc.queryForList("SELECT version || ' ' || type FROM " + tabelle + " ORDER BY installed_rank",
                String.class);
    }

    @Test
    @DisplayName("Ohne Erweiterung entsteht nichts in der Datenbank")
    void ohneErweiterung() {
        migriere("gibt-es-nicht");

        assertThat(testTabellen()).isEmpty();
    }

    @Test
    @DisplayName("V1 und V2 laufen auf dem gefuellten Schema, mit eigener Historie und ohne Platzhalter-Ersetzung")
    void eineErweiterung() {
        migriere("eine");

        assertThat(testTabellen()).containsExactly("erw_testerweiterung_plan", "flyway_erweiterung_testerweiterung");
        assertThat(historie("flyway_erweiterung_testerweiterung")).containsExactly("0 BASELINE", "1 SQL", "2 SQL");
        assertThat(jdbc.queryForList("SELECT titel FROM erw_testerweiterung_plan", String.class))
                .containsExactly("${platzhalter}");
    }

    @Test
    @DisplayName("Zweiter Start aendert nichts")
    void zweiterStart() {
        migriere("eine");
        List<Map<String, Object>> historie = jdbc.queryForList("SELECT * FROM flyway_erweiterung_testerweiterung");

        migriere("eine");

        assertThat(jdbc.queryForList("SELECT * FROM flyway_erweiterung_testerweiterung")).isEqualTo(historie);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM erw_testerweiterung_plan", Long.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("Zwei Erweiterungen haben beide eine V1 und stoeren sich nicht, auch bei gleichem Namensanfang")
    void zweiErweiterungen() {
        migriere("zwei");

        assertThat(testTabellen()).containsExactlyInAnyOrder("erw_testerweiterung_plan", "erw_testerweiterung2_liste",
                "flyway_erweiterung_testerweiterung", "flyway_erweiterung_testerweiterung2");
        assertThat(historie("flyway_erweiterung_testerweiterung")).containsExactly("0 BASELINE", "1 SQL");
        assertThat(historie("flyway_erweiterung_testerweiterung2")).containsExactly("0 BASELINE", "1 SQL");
    }

    @Test
    @DisplayName("Nachtraeglich geaenderte Migration: Start bricht ab und nennt die Erweiterung")
    void geaenderteMigration() {
        migriere("eine");

        assertThatThrownBy(() -> migriere("geaendert"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"testerweiterung\"")
                .hasStackTraceContaining("checksum mismatch");
    }

    @Test
    @DisplayName("Fehlerhafte Migration: Start bricht ab, nennt die Erweiterung und laesst keine halbe Tabelle zurueck")
    void fehlerhafteMigration() {
        assertThatThrownBy(() -> migriere("fehlerhaft"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"testerweiterung\"")
                .hasStackTraceContaining("gibt_es_nicht");
        assertThat(testTabellen()).doesNotContain("erw_testerweiterung_kaputt");
    }

    @Test
    @DisplayName("Ungueltiger Ordnername: Abbruch, bevor irgendeine Erweiterung etwas anlegt")
    void ungueltigerOrdnername() {
        assertThatThrownBy(() -> migriere("ungueltig"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"Falscher_Name\"");
        assertThat(testTabellen()).isEmpty();
    }
}
