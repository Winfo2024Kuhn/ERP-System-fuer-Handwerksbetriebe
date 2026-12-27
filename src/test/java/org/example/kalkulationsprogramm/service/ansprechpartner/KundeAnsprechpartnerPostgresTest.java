package org.example.kalkulationsprogramm.service.ansprechpartner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Anrede;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.dto.ansprechpartner.AnsprechpartnerFelderDto;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.telefon.RufnummernZuordnungService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gleichzeitige Änderungen an den Ansprechpartnern eines Kunden gegen echtes PostgreSQL (Zeilensperre, Teilindex,
 * {@code @Version} am Kunden). Läuft nur mit {@code -Dkompat.db.url=jdbc:postgresql://…} (Wegwerf-Datenbank).
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ FlywayStartSetupConfig.class, KundeAnsprechpartnerService.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class KundeAnsprechpartnerPostgresTest {

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> System.getProperty("kompat.db.url"));
        r.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        r.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        r.add("spring.flyway.locations", () -> "classpath:db/postgresql/migration");
        r.add("spring.datasource.hikari.maximum-pool-size", () -> "5");
        r.add("spring.datasource.hikari.minimum-idle", () -> "0");
        r.add("spring.datasource.username", () -> System.getProperty("kompat.db.user", "kompat"));
        r.add("spring.datasource.password", () -> System.getProperty("kompat.db.pass", "kompat"));
    }

    @MockitoBean
    RufnummernZuordnungService rufnummern;
    @Autowired
    KundeAnsprechpartnerService service;
    @Autowired
    KundeRepository kunden;
    @Autowired
    JdbcTemplate jdbc;

    private Long kundeId;

    @BeforeEach
    void anlegen() {
        Kunde kunde = new Kunde();
        kunde.setKundennummer("K-" + UUID.randomUUID().toString().substring(0, 8));
        kunde.setName("Musterbau GmbH");
        kunde.setAnrede(Anrede.FIRMA);
        kundeId = kunden.save(kunde).getId();
    }

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM kunde WHERE id = ?", kundeId);
    }

    private Long person(String vorname, String anrede) {
        AnsprechpartnerFelderDto e = new AnsprechpartnerFelderDto();
        e.setAnrede(anrede);
        e.setVorname(vorname);
        e.setNachname("Mustermann");
        return service.anlegen(kundeId, e).getId();
    }

    private void gleichzeitig(List<Runnable> aufrufe) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(aufrufe.size())) {
            List<Future<?>> laufend = new ArrayList<>();
            for (Runnable aufruf : aufrufe) {
                laufend.add(pool.submit(() -> {
                    start.await();
                    aufruf.run();
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : laufend) {
                f.get(30, TimeUnit.SECONDS);
            }
        }
    }

    private void genauEinHauptansprechpartnerPasstZumKunden() {
        assertThat(jdbc.queryForObject("SELECT string_agg(vorname || ' ' || nachname || ' ' || anrede, ',') "
                + "FROM kunde_ansprechpartner WHERE kunde_id = ? AND hauptansprechpartner", String.class, kundeId))
                .doesNotContain(",")
                .isEqualTo(jdbc.queryForObject("SELECT ansprechspartner || ' ' || ansprechpartner_anrede FROM kunde WHERE id = ?",
                        String.class, kundeId));
    }

    @Test
    @DisplayName("Zwei legen gleichzeitig den ersten Ansprechpartner an: genau einer wird Hauptansprechpartner")
    void gleichzeitigErsteAnlegen() throws Exception {
        gleichzeitig(List.of(() -> person("Max", "HERR"), () -> person("Erika", "FRAU")));

        assertThat(service.liste(kundeId)).hasSize(2);
        genauEinHauptansprechpartnerPasstZumKunden();
    }

    @Test
    @DisplayName("Zwei wählen gleichzeitig verschiedene Hauptansprechpartner: beide klappen, einer bleibt")
    void gleichzeitigUmschalten() throws Exception {
        person("Max", "HERR");
        Long erika = person("Erika", "FRAU");
        Long paula = person("Paula", "FRAU");

        for (int i = 0; i < 5; i++) {
            gleichzeitig(List.of(() -> service.macheZumHaupt(kundeId, erika), () -> service.macheZumHaupt(kundeId, paula)));
            genauEinHauptansprechpartnerPasstZumKunden();
        }
    }

    @Test
    @DisplayName("Ein Kunde im alten Stand überschreibt den neuen Hauptansprechpartner nicht")
    void altesKundenformular() {
        person("Max", "HERR");
        Long erika = person("Erika", "FRAU");
        Kunde alterStand = kunden.findById(kundeId).orElseThrow();
        service.macheZumHaupt(kundeId, erika);

        alterStand.setOrt("Musterstadt");
        assertThatThrownBy(() -> kunden.saveAndFlush(alterStand)).isInstanceOf(OptimisticLockingFailureException.class);
        genauEinHauptansprechpartnerPasstZumKunden();
    }

    @Test
    @DisplayName("Hauptansprechpartner löschen leert den Kunden, niemand rückt nach")
    void loeschen() {
        Long max = person("Max", "HERR");
        person("Erika", "FRAU");

        service.loeschen(kundeId, max);

        Kunde kunde = kunden.findById(kundeId).orElseThrow();
        assertThat(kunde.getAnsprechspartner()).isNull();
        assertThat(kunde.anredeAnschreiben()).isEqualTo(Anrede.FIRMA);
        assertThat(service.liste(kundeId)).singleElement()
                .satisfies(p -> assertThat(p.isHauptansprechpartner()).isFalse());
    }
}
