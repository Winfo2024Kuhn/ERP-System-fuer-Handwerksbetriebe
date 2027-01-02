package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.LieferungStand.GEKLAERT;
import static org.example.kalkulationsprogramm.domain.LieferungStand.IN_ORDNUNG;
import static org.example.kalkulationsprogramm.domain.LieferungStand.NICHT_KONTROLLIERT;
import static org.example.kalkulationsprogramm.domain.LieferungStand.REKLAMATION_OFFEN;
import static org.example.kalkulationsprogramm.domain.LieferungStand.TEILLIEFERUNG;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.example.kalkulationsprogramm.service.AufteilungsUebernahme;
import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PositionsSuchtext;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Dokument;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Eintrag;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Nachweis;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Zeile;
import org.example.kalkulationsprogramm.service.LieferantDateiablage;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionNachtrag;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.reklamation.ReklamationErfassung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lädt die ganze Demo wie {@code scripts/demo/einrichten.sh} und fragt die echten Services, ob jeder Fall aus
 * {@code demo-wareneingang.sql} noch zeigt, was die Vorführung verspricht. Ändert sich eine Regel, fällt es hier auf.
 *
 * <p>Nur gegen eine eigene leere Wegwerf-Datenbank: {@code -Ddemo.pg.url=jdbc:postgresql://…}, Zugang wie bei den
 * Kompat-Tests. In eine gefüllte Datenbank laden die Demo-Daten nicht.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({FlywayStartSetupConfig.class, TelefonKonfiguration.class, WareneingangEinstellung.class, SystemSettingsService.class,
        LieferungsPositionen.class, GeltendeBestellung.class, LieferantDokumentPositionNachtrag.class,
        LieferantDokumentPositionService.class, AufteilungsUebernahme.class, BelegnetzLader.class, RechnungsRueckstellung.class,
        WareneingangVerlaufBuch.class, WareneingangListe.class, LieferungZeilen.class, NachweisAbfrage.class,
        NachweisBelege.class, MangelReklamation.class, ReklamationErfassung.class, LieferantDateiablage.class,
        WareneingangTestBasis.Konfiguration.class})
@EnabledIfSystemProperty(named = "demo.pg.url", matches = "jdbc:postgresql:.*")
class DemoWareneingangPostgresTest {

    private static final String PRUEFER_PROJEKT = "Neubau Wohnanlage Hafen, Haus B";

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> System.getProperty("demo.pg.url"));
        r.add("spring.datasource.username", () -> System.getProperty("kompat.db.user", "kompat"));
        r.add("spring.datasource.password", () -> System.getProperty("kompat.db.pass", "kompat"));
        r.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        r.add("spring.datasource.hikari.maximum-pool-size", () -> "3");
        r.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        r.add("spring.flyway.locations", () -> "classpath:db/postgresql/migration");
        r.add("upload.path", () -> "target/test-demo-wareneingang");
    }

    @Autowired DataSource datenquelle;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired PlatformTransactionManager transaktionen;
    @Autowired WareneingangListe liste;
    @Autowired NachweisAbfrage nachweise;
    @Autowired LieferungsPositionen vergleich;
    @Autowired RechnungsRueckstellung rueckstellung;
    @Autowired MangelReklamation mangelReklamation;

    private TransactionTemplate tx;

    @BeforeEach
    void ladeDemo() throws Exception {
        tx = new TransactionTemplate(transaktionen);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM system_setting WHERE setting_key = 'demo.instanz'",
                Integer.class) > 0) {
            return;
        }
        // Eine Verbindung und eine Transaktion wie in einrichten.sh: Die Teile teilen sich Hilfsfunktionen und Sperre.
        try (Connection verbindung = datenquelle.getConnection(); Statement befehl = verbindung.createStatement()) {
            verbindung.setAutoCommit(false);
            for (Path datei : DemoWareneingangTest.geladeneDateien()) {
                befehl.execute(Files.readString(datei));
            }
            verbindung.commit();
        }
    }

    @Test
    @DisplayName("Jede Lieferung hat den Stand, den die Vorführung zeigt")
    void staende() {
        Map<String, Object> staende = liste.liste(null, null, null, PageRequest.ofSize(100)).eintraege().stream()
                .collect(Collectors.toMap(Zeile::nummer, Zeile::stand));

        assertThat(staende).containsExactlyInAnyOrderEntriesOf(Map.ofEntries(
                Map.entry("SB-LS-77930", NICHT_KONTROLLIERT), Map.entry("SM-LS-795", NICHT_KONTROLLIERT),
                Map.entry("SB-LS-77901", REKLAMATION_OFFEN), Map.entry("SB-LS-77866", GEKLAERT),
                Map.entry("SM-LS-772", TEILLIEFERUNG), Map.entry("SB-LS-77820", TEILLIEFERUNG),
                Map.entry("SB-LS-77852", IN_ORDNUNG), Map.entry("SB-LS-77840", IN_ORDNUNG),
                Map.entry("SB-LS-77812", IN_ORDNUNG), Map.entry("VZ-LS-8231", IN_ORDNUNG),
                Map.entry("SB-LS-77544", IN_ORDNUNG), Map.entry("SM-LS-781", IN_ORDNUNG)));
        assertThat(liste.zahl().zuTun()).isEqualTo(3);
    }

    @Test
    @DisplayName("Zurückgestellt sind nur die Rechnungen über fehlende Rohre und fehlende Anker")
    void zurueckgestellteRechnungen() {
        Map<String, String> gruende = tx.execute(s -> {
            List<LieferantGeschaeftsdokument> alle = em.createQuery("SELECT g FROM LieferantGeschaeftsdokument g "
                    + "JOIN FETCH g.dokument d WHERE d.typ = :typ", LieferantGeschaeftsdokument.class)
                    .setParameter("typ", LieferantDokumentTyp.RECHNUNG).getResultList();
            Map<Long, String> nummern = alle.stream().collect(Collectors.toMap(LieferantGeschaeftsdokument::getId,
                    LieferantGeschaeftsdokument::getDokumentNummer));
            return rueckstellung.fuer(alle).entrySet().stream().collect(Collectors.toMap(
                    e -> nummern.get(e.getKey()), e -> e.getValue().grund().toString()));
        });

        assertThat(gruende).containsExactlyInAnyOrderEntriesOf(
                Map.of("SB-24630", "REKLAMATION_OFFEN", "SM-772", "WARE_FEHLT"));
    }

    @Test
    @DisplayName("Vorführfall „Mangel klären“: acht von zehn Rohren, Foto, danach ist die Rechnung frei")
    void mangelKlaeren() {
        Nachweis n = nachweis("SB-LS-77901");

        assertThat(n.positionen().getFirst()).satisfies(p -> {
            assertThat(p.lautLieferschein()).isEqualByComparingTo("10");
            assertThat(p.angekommen()).isEqualByComparingTo("8");
            assertThat(p.mangelOffen()).isTrue();
            assertThat(p.bemerkung()).isNotBlank();
        });
        assertThat(n.fotos()).hasSize(1);
        assertThat(rechnung(n)).satisfies(r -> {
            assertThat(r.nummer()).isEqualTo("SB-24630");
            assertThat(r.zurueckgestellt()).isTrue();
            assertThat(r.freiNachKlaerung()).isTrue();
        });
        // Der gespeicherte Text ist genau der, den das Programm schreiben würde.
        tx.executeWithoutResult(s -> {
            s.setRollbackOnly();
            WareneingangKontrolle kontrolle = em.find(WareneingangKontrolle.class, n.kontrolle().id());
            String gespeichert = kontrolle.getReklamation().getBeschreibung();
            mangelReklamation.schreibeNeu(kontrolle);
            assertThat(gespeichert).isEqualTo(kontrolle.getReklamation().getBeschreibung());
        });
    }

    @Test
    @DisplayName("Geklärt und berichtigt: Der Verlauf erzählt, was passiert ist")
    void verlauf() {
        Nachweis geklaert = nachweis("SB-LS-77866");
        assertThat(geklaert.verlauf()).extracting(e -> e.art().name())
                .containsExactly("GEKLAERT", "FOTO", "FOTO", "KONTROLLIERT");
        assertThat(geklaert.fotos()).hasSize(2);
        assertThat(geklaert.kontrolle().klaerung().ergebnis()).hasToString("GUTSCHRIFT");

        Nachweis berichtigt = nachweis("SB-LS-77840");
        assertThat(berichtigt.verlauf()).extracting(e -> e.art().name())
                .containsExactly("REKLAMATION", "BERICHTIGT", "KONTROLLIERT");
        assertThat(berichtigt.verlauf().get(1).text()).contains("angekommen 10 → 12 Stk", "Grund: ");
        assertThat(berichtigt.kontrolle().ergebnis()).hasToString("PASST");
        assertThat(List.of(geklaert, berichtigt)).allSatisfy(n -> assertThat(n.verlauf()).extracting(Eintrag::am)
                .isSortedAccordingTo((a, b) -> b.compareTo(a)));
    }

    @Test
    @DisplayName("Prüfer-Nachweis im Projekt: jede Position mit Werkstoff und Charge")
    void nachweisImProjekt() {
        Long projekt = jdbc.queryForObject("SELECT id FROM projekt WHERE bauvorhaben = ?", Long.class, PRUEFER_PROJEKT);

        List<Zeile> zeilen = liste.liste(null, null, projekt, PageRequest.ofSize(100)).eintraege();

        assertThat(zeilen).extracting(Zeile::nummer).containsExactlyInAnyOrder("SB-LS-77901", "SB-LS-77866",
                "SB-LS-77852", "SB-LS-77840", "SB-LS-77820", "SB-LS-77544");
        assertThat(zeilen).allSatisfy(z -> assertThat(nachweis(z.nummer()).positionen()).isNotEmpty().allSatisfy(p -> {
            assertThat(p.werkstoff()).isNotBlank();
            assertThat(p.charge()).isNotBlank();
        }));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SB-LS-77901", "SB-LS-77866", "SM-LS-772", "SB-LS-77852", "SB-LS-77840", "SB-LS-77812",
            "VZ-LS-8231", "SB-LS-77544", "SM-LS-781"})
    @DisplayName("Bestellt, schon geliefert und Hinweis stehen so da, wie das Programm sie berechnet")
    void kontrolleWieBerechnet(String nummer) {
        var berechnet = tx.execute(s -> vergleich.vergleiche(id(nummer))).positionen();

        assertThat(nachweis(nummer).positionen()).usingRecursiveComparison().withEqualsForType(
                (a, b) -> a.compareTo(b) == 0, BigDecimal.class)
                .comparingOnlyFields("bezeichnung", "artikelnummer", "werkstoff", "abmessung", "charge", "einheit",
                        "bestellt", "bestelltEinheit", "lautLieferschein", "schonGeliefert", "hinweis")
                .isEqualTo(berechnet);
    }

    @Test
    @DisplayName("Am Handy: eine Lieferung passt ganz, bei der anderen kommt noch etwas")
    void nochNichtKontrolliert() {
        assertThat(nachweis("SB-LS-77930").positionen()).hasSize(2).allSatisfy(p -> assertThat(p.hinweis()).isNull());
        assertThat(nachweis("SM-LS-795").positionen()).extracting(p -> p.hinweis())
                .containsExactly(WareneingangHinweis.NOCH_OFFEN, null, null);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM abteilung a WHERE NOT EXISTS (SELECT 1 FROM "
                + "abteilung_dokument_berechtigung b WHERE b.abteilung_id = a.id AND b.dokument_typ = 'LIEFERSCHEIN' "
                + "AND b.darf_scannen)", Integer.class)).isZero();
    }

    @Test
    @DisplayName("Die alte Vorführung bleibt: nur zwei Rechnungen sind noch zuzuordnen, Beträge passen zu den Zeilen")
    void uebrigeDemoUnveraendert() {
        assertThat(jdbc.queryForList("SELECT g.dokument_nummer || ' ' || g.betrag_netto FROM lieferant_dokument d "
                + "JOIN lieferant_geschaeftsdokument g ON g.id = d.id WHERE d.typ = 'RECHNUNG' AND NOT EXISTS "
                + "(SELECT 1 FROM lieferant_dokument_projekt_anteil a WHERE a.dokument_id = d.id)", String.class))
                .containsExactlyInAnyOrder("SB-24518 2585.60", "VZ-8231 1827.20");
        assertThat(jdbc.queryForList("SELECT g.dokument_nummer FROM lieferant_geschaeftsdokument g JOIN "
                + "lieferant_dokument_position p ON p.geschaeftsdokument_id = g.id WHERE g.betrag_netto IS NOT NULL "
                + "GROUP BY g.id HAVING SUM(p.gesamtpreis_netto) <> g.betrag_netto", String.class)).isEmpty();
        List<LieferantDokumentPosition> positionen = tx.execute(s -> em.createQuery(
                "SELECT p FROM LieferantDokumentPosition p", LieferantDokumentPosition.class).getResultList());
        assertThat(positionen).isNotEmpty().allSatisfy(p -> assertThat(p.getSuchtext()).isEqualTo(
                PositionsSuchtext.bilde(p.getBezeichnung(), p.getExterneArtikelnummer(), p.getWerkstoff(),
                        p.getCharge(), p.getAbmessung())));
    }

    private Nachweis nachweis(String nummer) {
        return nachweise.lade(id(nummer), null, EnumSet.allOf(LieferantDokumentTyp.class), true);
    }

    private Long id(String nummer) {
        return jdbc.queryForObject("SELECT id FROM lieferant_geschaeftsdokument WHERE dokument_nummer = ?", Long.class,
                nummer);
    }

    private static Dokument rechnung(Nachweis n) {
        return n.dokumente().stream().filter(d -> d.zurueckgestellt() != null).findFirst().orElseThrow();
    }
}
