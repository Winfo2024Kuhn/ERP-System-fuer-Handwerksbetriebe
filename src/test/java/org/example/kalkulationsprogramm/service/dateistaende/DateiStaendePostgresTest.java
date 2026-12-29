package org.example.kalkulationsprogramm.service.dateistaende;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;

import java.nio.file.Files;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link DateiStaendeTestfaelle} gegen echtes PostgreSQL mit V485, dazu das Zeitlimit der Sperre. Nur mit
 * {@code -Dkompat.db.url=jdbc:postgresql://…} (Wegwerf-Datenbank, siehe BACKEND_ARCH.md).
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
// Auch für die Methoden hier: Sonst gälte die Test-Transaktion von @DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DateiStaendePostgresTest extends DateiStaendeTestfaelle {

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        r.add("file.upload-dir", UPLOADS::toString);
        r.add("spring.datasource.url", () -> System.getProperty("kompat.db.url"));
        r.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        r.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        r.add("spring.flyway.locations", () -> "classpath:db/postgresql/migration");
        r.add("spring.datasource.hikari.connection-init-sql", () -> "SET client_encoding TO 'UTF8'");
        // Kleiner Pool: viele Kontexte im Cache teilen sich die 100 Verbindungen der CI-Datenbank
        r.add("spring.datasource.hikari.maximum-pool-size", () -> "3");
        r.add("spring.datasource.hikari.minimum-idle", () -> "0");
        r.add("spring.datasource.username", () -> System.getProperty("kompat.db.user", "kompat"));
        r.add("spring.datasource.password", () -> System.getProperty("kompat.db.pass", "kompat"));
    }

    @Test
    void gesperrteDateiMeldetNachDemZeitlimit409() throws Exception {
        verwaltung.schalte(name, true);
        CountDownLatch gesperrt = new CountDownLatch(1);
        CountDownLatch fertig = new CountDownLatch(1);
        CompletableFuture<Void> andere = CompletableFuture.runAsync(() -> transaktion.executeWithoutResult(s -> {
            sperre.sperre(name).orElseThrow();
            gesperrt.countDown();
            warte(fertig);
        }));
        try {
            // Scheitert der andere Lauf schon vor der Sperre, soll sein Fehler sichtbar sein
            CompletableFuture.anyOf(andere, CompletableFuture.runAsync(() -> warte(gesperrt)))
                    .get(10, TimeUnit.SECONDS);
            assertThat(gesperrt.getCount()).isZero();
            erwarteFehler(409, "gerade gesichert", () -> verwaltung.schalte(name, false));
        } finally {
            fertig.countDown();
        }
        andere.get(10, TimeUnit.SECONDS);
        assertThat(dto().aktiv()).isTrue();
    }

    /**
     * Ohne Kopfsatz hält nur der vorübergehend angelegte das Einschalten auf, bis die alten Dateien
     * gelöscht sind. Nur hier: H2 zeigt nicht, dass jemand an der eindeutigen Spalte wartet.
     */
    @Test
    void einschaltenWartetAufDasAufraeumenAuchOhneKopfsatz() throws Exception {
        Files.writeString(Files.createDirectories(standOrdner(name)).resolve("1.xlsx"), "Rest");
        CountDownLatch vorDemLoeschen = new CountDownLatch(1);
        CountDownLatch weiter = new CountDownLatch(1);
        doAnswer(inv -> {
            vorDemLoeschen.countDown();
            warte(weiter);
            return inv.callRealMethod();
        }).when(ablage).raeumeAuf(name, Set.of());
        CompletableFuture<Void> aufraeumen = CompletableFuture.runAsync(aufraeumung::raeumeAuf);
        CompletableFuture<Void> einschalten;
        try {
            assertThat(vorDemLoeschen.await(10, TimeUnit.SECONDS)).isTrue();
            einschalten = CompletableFuture.runAsync(() -> verwaltung.schalte(name, true));
            warteBisJemandAnEinerSperreWartet();
        } finally {
            weiter.countDown();
        }
        aufraeumen.get(10, TimeUnit.SECONDS);
        einschalten.get(10, TimeUnit.SECONDS);

        assertThat(dto().aktiv()).isTrue();
        assertThat(inhalte()).containsExactly("Stand 1");
        assertThat(dateienInAblage()).containsExactly("1.xlsx");
    }
}
