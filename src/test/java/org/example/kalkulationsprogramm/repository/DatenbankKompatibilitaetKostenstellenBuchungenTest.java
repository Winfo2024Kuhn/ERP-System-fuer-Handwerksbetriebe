package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Buchungen einer Kostenstelle ({@link KostenstellenBuchungRepositoryErweiterung}) gegen echtes
 * PostgreSQL: das native SQL über die drei Quellen (UNION ALL), Rundung des Jahresanteils, Lage
 * leerer Datumswerte beim Sortieren und die Suche mit LIKE-Escape. Dieselben Fälle wie auf H2, in
 * zurückgerollten Transaktionen; jede Kostenstelle und jeder Lieferant trägt eine eigene Kennung.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetKostenstellenBuchungenTest extends KostenstellenBuchungenTestfaelle {

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }
}
