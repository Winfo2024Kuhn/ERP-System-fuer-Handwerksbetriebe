package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Migration V464 gegen echtes PostgreSQL: Ein Rechnungsdoppel ohne Typ-Kürzel („2025/03/00012“) bekommt den
 * Bezahlt-Haken seines Zwillings mit Kürzel („RE-2025/03/00012“) im selben Projekt – sonst bleibt die bezahlte
 * Rechnung unter „Kommt noch rein“ und im Mahnlauf (Issue #503). Gelöscht oder sonst geändert wird nichts,
 * ein zweiter Lauf ändert nichts mehr. Läuft nur mit {@code -Dkompat.db.url=…}.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class RechnungsdoppelBezahltAngleichenPostgresTest {

    private static final String MIGRATION =
            "db/postgresql/migration/V464__rechnungsdoppel_bezahlt_angleichen.sql";
    private static final String MARKE = "Mustermann-Doppel";

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ProjektRepository projekte;
    @Autowired
    KundeRepository kunden;
    @Autowired
    ProjektDokumentRepository dokumente;

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM projekt_geschaeftsdokument WHERE id IN (SELECT pd.id FROM projekt_dokument pd "
                + "JOIN projekt p ON p.id = pd.projekt WHERE p.bauvorhaben = ?)", MARKE);
        jdbc.update("DELETE FROM projekt_dokument WHERE projekt IN (SELECT id FROM projekt WHERE bauvorhaben = ?)",
                MARKE);
        jdbc.update("DELETE FROM projekt WHERE bauvorhaben = ?", MARKE);
        jdbc.update("DELETE FROM kunde WHERE name = ?", MARKE);
    }

    @Test
    void doppelOhneKuerzelUebernimmtBezahltVomZwillingImSelbenProjekt() {
        Projekt projekt = projekt("D1");
        Projekt anderes = projekt("D2");
        Long mitKuerzel = rechnung(projekt, "RE-2099/03/00012", true);
        Long ohneKuerzel = rechnung(projekt, "2099/03/00012", false);
        Long grossKleinAnders = rechnung(projekt, "sr-2099/03/00013", true);
        Long ohneKuerzelKlein = rechnung(projekt, "2099/03/00013", false);
        Long offenesOriginal = rechnung(projekt, "RE-2099/03/00014", false);
        Long offenesDoppel = rechnung(projekt, "2099/03/00014", false);
        Long anderesProjekt = rechnung(anderes, "2099/03/00012", false);
        long vorher = anzahlZeilen();

        migrationAusfuehren();

        assertThat(bezahlt(ohneKuerzel)).as("Doppel übernimmt den Haken").isTrue();
        assertThat(bezahlt(ohneKuerzelKlein)).as("Kürzel klein geschrieben").isTrue();
        assertThat(bezahlt(mitKuerzel)).isTrue();
        assertThat(bezahlt(grossKleinAnders)).isTrue();
        assertThat(bezahlt(offenesOriginal)).as("offener Zwilling bleibt offen").isFalse();
        assertThat(bezahlt(offenesDoppel)).as("nur angleichen, wenn der Zwilling bezahlt ist").isFalse();
        assertThat(bezahlt(anderesProjekt)).as("gleiche Nummer in anderem Projekt bleibt").isFalse();
        assertThat(anzahlZeilen()).as("nichts gelöscht").isEqualTo(vorher);
    }

    @Test
    void zweiterLaufAendertNichtsUndBezahltesDoppelBleibtBezahlt() {
        Projekt projekt = projekt("D3");
        rechnung(projekt, "RE-2099/04/00001", true);
        Long doppel = rechnung(projekt, "2099/04/00001", false);
        Long schonBezahltesDoppel = rechnung(projekt, "2099/04/00002", true);
        rechnung(projekt, "RE-2099/04/00002", false);

        migrationAusfuehren();
        migrationAusfuehren();

        assertThat(bezahlt(doppel)).isTrue();
        assertThat(bezahlt(schonBezahltesDoppel)).as("ein bezahltes Doppel wird nie zurückgesetzt").isTrue();
    }

    private void migrationAusfuehren() {
        new ResourceDatabasePopulator(new ClassPathResource(MIGRATION)).execute(jdbc.getDataSource());
    }

    private Projekt projekt(String auftragsnummer) {
        Kunde kunde = new Kunde();
        kunde.setName(MARKE);
        kunde.setKundennummer("KN-" + auftragsnummer + "-DOPPEL");
        kunde = kunden.save(kunde);
        Projekt projekt = new Projekt();
        projekt.setBauvorhaben(MARKE);
        projekt.setKundenId(kunde);
        projekt.setAuftragsnummer(auftragsnummer + "-DOPPEL");
        projekt.setAnlegedatum(LocalDate.of(2099, 3, 1));
        projekt.setBruttoPreis(BigDecimal.ZERO);
        projekt.setBezahlt(false);
        return projekte.saveAndFlush(projekt);
    }

    private Long rechnung(Projekt projekt, String nummer, boolean bezahlt) {
        ProjektGeschaeftsdokument dokument = new ProjektGeschaeftsdokument();
        dokument.setProjekt(projekt);
        dokument.setDokumentid(nummer);
        dokument.setGeschaeftsdokumentart("Rechnung");
        dokument.setOriginalDateiname(nummer + ".pdf");
        dokument.setGespeicherterDateiname(java.util.UUID.randomUUID() + ".pdf");
        dokument.setRechnungsdatum(LocalDate.of(2099, 3, 15));
        dokument.setBruttoBetrag(new BigDecimal("119.00"));
        dokument.setBezahlt(bezahlt);
        return dokumente.saveAndFlush(dokument).getId();
    }

    private boolean bezahlt(Long id) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject("SELECT bezahlt FROM projekt_geschaeftsdokument WHERE id = ?", Boolean.class, id));
    }

    private long anzahlZeilen() {
        Long anzahl = jdbc.queryForObject("SELECT count(*) FROM projekt_geschaeftsdokument", Long.class);
        return anzahl == null ? 0 : anzahl;
    }
}
