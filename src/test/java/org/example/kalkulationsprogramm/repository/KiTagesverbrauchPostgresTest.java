package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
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
 * Tageszähler für KI-Aufrufe gegen echtes PostgreSQL: Das UPSERT zählt atomar hoch und bleibt auch
 * bei gleichzeitigen Aufrufen genau an der Grenze stehen. Läuft nur mit {@code -Dkompat.db.url=…}.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class KiTagesverbrauchPostgresTest {

    private static final String FUNKTION = "TEST_ZAEHLER";
    private static final LocalDate TAG = LocalDate.of(2026, 12, 13);

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired KiTagesverbrauchRepository verbrauch;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM ki_tagesverbrauch WHERE funktion = ?", FUNKTION);
    }

    @Test
    void zaehltBisZurGrenzeUndNichtDarueber() {
        assertThat(verbrauch.reserviere(FUNKTION, TAG, 2)).isTrue();
        assertThat(verbrauch.reserviere(FUNKTION, TAG, 2)).isTrue();
        assertThat(verbrauch.reserviere(FUNKTION, TAG, 2)).isFalse();
        assertThat(verbrauch.anzahlAm(FUNKTION, TAG)).contains(2);
        assertThat(verbrauch.reserviere(FUNKTION, TAG.plusDays(1), 2)).isTrue();
        assertThat(verbrauch.summeAb(FUNKTION, TAG)).isEqualTo(3L);
        assertThat(verbrauch.summeAb(FUNKTION, TAG.plusDays(1))).isEqualTo(1L);
    }

    @Test
    void gleichzeitigeAufrufeUeberschreitenDieGrenzeNicht() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Boolean>> aufrufe = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                aufrufe.add(() -> verbrauch.reserviere(FUNKTION, TAG, 25));
            }
            long erlaubt = 0;
            for (Future<Boolean> f : pool.invokeAll(aufrufe)) {
                if (f.get()) {
                    erlaubt++;
                }
            }
            assertThat(erlaubt).isEqualTo(25);
            assertThat(verbrauch.anzahlAm(FUNKTION, TAG)).contains(25);
        } finally {
            pool.shutdownNow();
        }
    }
}
