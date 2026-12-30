package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * „Neue Artikelnummern“ gegen echtes PostgreSQL: das native SQL des Fragments (CTE, ROW_NUMBER, NULLS LAST,
 * Liste als Parameter, Seitenschnitt) und das Ausblenden mit ON CONFLICT nach V471. Dieselben Fälle wie
 * auf H2, in zurückgerollten Transaktionen.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetOffeneArtikelnummernTest extends OffeneArtikelnummernTestfaelle {

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    /** Datum minus Datum ergibt nur in PostgreSQL Tage, deshalb nicht bei den gemeinsamen Fällen. */
    @Test
    void lieferzeitNurAusDerGeltendenAuftragsbestaetigung() {
        assertThat(geschaeftsdaten.calculateAverageLieferzeitByLieferantId(zweiFassungen())).isEqualTo(4.0);
    }
}
