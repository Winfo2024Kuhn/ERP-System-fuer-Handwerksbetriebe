package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.List;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * „Vergangene“ Bestellungen ({@link VergangeneKettenRepositoryErweiterung}) gegen echtes PostgreSQL: dieselben Fälle
 * wie auf H2, dazu das Ende der Rekursion über {@code UNION} (H2 zählt dafür Schritte).
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetVergangeneKettenTest extends VergangeneKettenTestfaelle {

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    /**
     * Die Fälle prüfen „alle Ketten“: Reste anderer Testklassen ausblenden. Dazu Dokumente ohne Lieferant zulassen, die
     * das Schema sonst verbietet. Beides wird mit dem Test zurückgerollt.
     */
    @BeforeEach
    void ohneFremdeDokumente() {
        em.createNativeQuery("ALTER TABLE lieferant_dokument ALTER COLUMN lieferant_id DROP NOT NULL").executeUpdate();
        em.createNativeQuery("TRUNCATE TABLE lieferant_dokument CASCADE").executeUpdate();
    }

    /**
     * Wächst die Zahl der Durchläufe einer Tabelle mit der Zahl der Ketten, dauert die Seite bei einigen Tausend
     * Dokumenten Sekunden. Erlaubt sind nur ein paar Durchläufe je Schritt der Rekursion.
     */
    @Test
    @DisplayName("Der Abfrageplan durchläuft keine Tabelle einmal je Kette")
    void abfrageplanOhneTabellendurchlaufJeKette() {
        em.createNativeQuery("INSERT INTO lieferant_dokument (id, lieferant_id, typ, upload_datum, ausgeblendet,"
                + " original_dateiname) SELECT -i, (SELECT MIN(l.id) FROM lieferanten l),"
                + " CASE WHEN i % 2 = 0 THEN 'RECHNUNG' ELSE 'LIEFERSCHEIN' END, now(), TRUE, 'beleg.pdf'"
                + " FROM generate_series(1, 3000) i").executeUpdate();
        em.createNativeQuery("INSERT INTO lieferant_dokument_verknuepfung (dokument_id, verknuepft_id)"
                + " SELECT -2 * i, -2 * i + 1 FROM generate_series(1, 1500) i").executeUpdate();
        for (String tabelle : List.of("lieferant_dokument", "lieferant_dokument_verknuepfung", "lieferanten")) {
            em.createNativeQuery("ANALYZE " + tabelle).executeUpdate();
        }
        var filter = new VergangeneKettenRepositoryErweiterung.Filter(EnumSet.allOf(LieferantDokumentTyp.class), null,
                null, null, null, List.of(new VergangeneKettenRepositoryErweiterung.Suchwort("%beleg%",
                        EnumSet.noneOf(LieferantDokumentTyp.class))));
        var abfrage = VergangeneKettenSql.seite(filter, 0);
        var erklaert = em.createNativeQuery("EXPLAIN (ANALYZE, TIMING OFF) " + abfrage.sql());
        abfrage.parameter().forEach(erklaert::setParameter);

        List<String> durchlaeufe = ((List<?>) erklaert.getResultList()).stream().map(String::valueOf)
                .filter(zeile -> zeile.contains("loops=") && (zeile.contains("Seq Scan") || zeile.contains("CTE Scan"))).toList();

        assertThat(durchlaeufe).isNotEmpty().allSatisfy(zeile -> assertThat(
                Integer.parseInt(zeile.replaceFirst(".*loops=(\\d++).*", "$1"))).as(zeile).isLessThan(20));
    }
}
