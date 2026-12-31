package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * V493 mit vorhandenen Zeugnissen. In einer zurückgerollten Transaktion und nur mit eigenen Zeilen, die Datenbank
 * teilen sich alle Kompat-Tests.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetZeugnisMigrationTest {

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry registry) {
        KompatibilitaetsDatenbank.eintragen(registry);
    }

    @Autowired JdbcTemplate jdbc;

    private Long lieferant;

    @BeforeEach
    void anlegen() {
        lieferant = jdbc.queryForObject("INSERT INTO lieferanten (lieferantenname) VALUES (?) RETURNING id",
                Long.class, "Muster Stahl GmbH " + UUID.randomUUID());
    }

    @Test
    @DisplayName("Jedes vorhandene Zeugnis bekommt einen Teil über alle Seiten mit seinen Zeilen, auch ohne Zeilen einen Platzhalter")
    void uebernimmtVorhandene() throws Exception {
        Long zwei = dokument("WERKSTOFFZEUGNIS");
        position(zwei, 2, "WARE", "Rundstahl 20");
        position(zwei, 1, "WARE", "Flachstahl 50x5");
        position(zwei, 3, "FRACHT", "Fracht");
        Long eins = dokument("WERKSTOFFZEUGNIS");
        position(eins, 1, "WARE", "Edelstahlrohr 42,4x2");
        Long leer = dokument("WERKSTOFFZEUGNIS");
        Long rechnung = dokument("RECHNUNG");
        position(rechnung, 1, "WARE", "Flachstahl 50x5");

        fuehreAus();

        assertThat(teile(zwei)).singleElement().satisfies(t -> assertThat(t).containsEntry("nr", 1)
                .containsEntry("seiten", null).containsEntry("bezeichnung", "Werkstoffzeugnis"));
        assertThat(zeilen(zwei)).containsExactly("1 Flachstahl 50x5", "2 Rundstahl 20");
        assertThat(teile(eins)).singleElement()
                .satisfies(t -> assertThat(t).containsEntry("bezeichnung", "Edelstahlrohr 42,4x2"));
        assertThat(zeilen(eins)).containsExactly("1 Edelstahlrohr 42,4x2");
        assertThat(zeilen(leer)).containsExactly("1 Werkstoffzeugnis");
        assertThat(platzhalter(leer)).containsExactly(true);
        assertThat(platzhalter(eins)).containsExactly(false);
        assertThat(teile(rechnung)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT stand FROM zeugnis_aufteilung WHERE dokument_id = ?", String.class, zwei))
                .isEqualTo("GANZ");
        assertThat(jdbc.queryForObject("SELECT a.positionen_bis = (SELECT MAX(p.id) FROM lieferant_dokument_position p "
                + "WHERE p.geschaeftsdokument_id = a.dokument_id) FROM zeugnis_aufteilung a WHERE a.dokument_id = ?",
                Boolean.class, zwei)).as("gilt als übernommen").isTrue();
    }

    @Test
    @DisplayName("Ein zweiter Lauf ändert nichts, auch nicht an einem inzwischen aufgeteilten Zeugnis")
    void zweiterLauf() throws Exception {
        Long zeugnis = dokument("WERKSTOFFZEUGNIS");
        position(zeugnis, 1, "WARE", "Flachstahl 50x5");
        fuehreAus();
        jdbc.update("UPDATE zeugnis_aufteilung SET stand = 'AUFGETEILT', von_hand = true WHERE dokument_id = ?", zeugnis);
        jdbc.update("INSERT INTO zeugnis_teil (dokument_id, nr, seiten, bezeichnung) VALUES (?, 2, '2', 'Rundstahl')",
                zeugnis);
        jdbc.update("INSERT INTO zeugnis_zeile (teil_id, nr, bezeichnung) SELECT id, 1, 'Rundstahl' FROM zeugnis_teil "
                + "WHERE dokument_id = ? AND nr = 2", zeugnis);
        List<Map<String, Object>> teile = teile(zeugnis);

        fuehreAus();

        assertThat(teile(zeugnis)).isEqualTo(teile);
        assertThat(zeilen(zeugnis)).containsExactly("1 Flachstahl 50x5", "1 Rundstahl");
        assertThat(jdbc.queryForObject("SELECT stand FROM zeugnis_aufteilung WHERE dokument_id = ?", String.class,
                zeugnis)).isEqualTo("AUFGETEILT");
    }

    @Test
    @DisplayName("Neue Dokumente dürfen aufgeteilt werden, ein zweiter Lauf ändert vorhandene nicht")
    void merkerJeDokument() throws Exception {
        Long neu = dokument("WERKSTOFFZEUGNIS");
        Long alt = dokument("WERKSTOFFZEUGNIS");
        jdbc.update("UPDATE lieferant_dokument SET zeugnis_aufteilen = false WHERE id = ?", alt);

        fuehreAus();

        assertThat(darfAufteilen(neu)).isTrue();
        assertThat(darfAufteilen(alt)).isFalse();
    }

    @Test
    @DisplayName("Mit dem Dokument verschwinden Teile und Zeilen")
    void loescheDokument() throws Exception {
        Long zeugnis = dokument("WERKSTOFFZEUGNIS");
        fuehreAus();

        jdbc.update("DELETE FROM lieferant_geschaeftsdokument WHERE id = ?", zeugnis);
        jdbc.update("DELETE FROM lieferant_dokument WHERE id = ?", zeugnis);

        assertThat(teile(zeugnis)).isEmpty();
    }

    private void fuehreAus() throws Exception {
        jdbc.execute(new ClassPathResource("db/postgresql/migration/V493__werkstoffzeugnisse_aufteilen.sql")
                .getContentAsString(StandardCharsets.UTF_8));
    }

    private boolean darfAufteilen(Long dokument) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT zeugnis_aufteilen FROM lieferant_dokument WHERE id = ?",
                Boolean.class, dokument));
    }

    private List<Map<String, Object>> teile(Long dokument) {
        return jdbc.queryForList("SELECT id, nr, seiten, bezeichnung FROM zeugnis_teil WHERE dokument_id = ? ORDER BY nr",
                dokument);
    }

    private List<String> zeilen(Long dokument) {
        return jdbc.queryForList("SELECT z.nr || ' ' || z.bezeichnung FROM zeugnis_zeile z JOIN zeugnis_teil t "
                + "ON t.id = z.teil_id WHERE t.dokument_id = ? ORDER BY t.nr, z.nr", String.class, dokument);
    }

    private List<Boolean> platzhalter(Long dokument) {
        return jdbc.queryForList("SELECT z.platzhalter FROM zeugnis_zeile z JOIN zeugnis_teil t ON t.id = z.teil_id "
                + "WHERE t.dokument_id = ?", Boolean.class, dokument);
    }

    private Long dokument(String typ) {
        Long id = jdbc.queryForObject("INSERT INTO lieferant_dokument (lieferant_id, typ, upload_datum) "
                + "VALUES (?, ?, CURRENT_TIMESTAMP) RETURNING id",
                Long.class, lieferant, typ);
        jdbc.update("INSERT INTO lieferant_geschaeftsdokument (id, bezahlt, genehmigt, lagerbestellung, "
                + "manuelle_pruefung_erforderlich) VALUES (?, false, false, false, false)", id);
        return id;
    }

    private void position(Long dokument, int nr, String art, String bezeichnung) {
        jdbc.update("INSERT INTO lieferant_dokument_position (geschaeftsdokument_id, position_nr, positions_art, "
                + "bezeichnung) VALUES (?, ?, ?, ?)", dokument, nr, art, bezeichnung);
    }
}
