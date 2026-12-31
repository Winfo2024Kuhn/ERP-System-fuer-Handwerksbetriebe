package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisFehlschlagAblaufTest;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/** Gescheiterte Läufe und die Abfrage für die Glocke: {@link ZeugnisFehlschlagAblaufTest} noch einmal gegen PostgreSQL. */
@TestPropertySource(properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetZeugnisFehlschlagTest extends ZeugnisFehlschlagAblaufTest {

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry registry) {
        KompatibilitaetsDatenbank.eintragen(registry);
    }
}
