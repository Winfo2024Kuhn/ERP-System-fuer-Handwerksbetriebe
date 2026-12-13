package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.SteuerberaterKontakt;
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
 * Migration V465 (Issue #385) gegen echtes PostgreSQL: Bestandsmails bekommen ihre Einordnung aus den
 * alten Spalten (Urteil von Hand vor Zuordnung vor bisherigem Ordner), Urteile wandern nach
 * {@code spam_urteil} (HAM_IMPLICIT als stilles Urteil), danach sind die alten Spalten weg ({@code is_spam}
 * bleibt als leere Hülle, weil der Index aus V443 sie bei jedem Lauf braucht). Ein zweiter
 * Lauf ändert nichts. Gelöscht wird keine Mail. Läuft nur mit {@code -Dkompat.db.url=…}.
 *
 * <p>Die Datenbank hat V465 beim Start schon hinter sich; der Test legt die alten Spalten deshalb
 * vorher wieder an und spielt die Migration erneut ein.</p>
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class EmailEinordnungMigrationPostgresTest {

    private static final String MIGRATION = "db/postgresql/migration/V465__email_einordnung.sql";
    private static final String MARKE = "@einordnung-migration.example>";
    private static final LocalDateTime VERARBEITET = LocalDateTime.of(2026, 11, 2, 9, 30);

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired EmailRepository emails;
    @Autowired SteuerberaterKontaktRepository steuerberater;
    @Autowired SpamUrteilRepository urteile;

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM email WHERE message_id LIKE ?", "%" + MARKE);
        jdbc.update("DELETE FROM steuerberater_kontakt WHERE email = ?", "kanzlei@einordnung-migration.example");
        for (String spalte : List.of("is_spam", "is_newsletter", "spam_score", "bayes_score")) {
            jdbc.execute("ALTER TABLE email DROP COLUMN IF EXISTS " + spalte);
        }
        // Zustand nach V465 wiederherstellen: is_spam bleibt als leere Hülle für V443
        jdbc.execute("ALTER TABLE email ADD COLUMN is_spam BOOLEAN");
    }

    @Test
    void bestandWirdEingeordnetUrteileWandernUndAlteSpaltenFallenWeg() {
        alteSpaltenWiederAnlegen();
        SteuerberaterKontakt kanzlei = new SteuerberaterKontakt();
        kanzlei.setName("Mustermann Steuerberatung");
        kanzlei.setEmail("kanzlei@einordnung-migration.example");
        kanzlei = steuerberater.saveAndFlush(kanzlei);

        Long spamVonHand = altbestand("spam-hand", true, false, 20, "SPAM", null);
        Long hamNewsletter = altbestand("ham-newsletter", false, true, 30, "HAM", null);
        Long hamAusSpam = altbestand("ham-spam", true, false, 95, "HAM", null);
        Long stillerHam = altbestand("ham-still", false, false, 10, "HAM_IMPLICIT", null);
        Long zugeordneterSpam = altbestand("zugeordnet", true, false, 99, null, kanzlei.getId());
        Long automatischSpam = altbestand("auto-spam", true, false, 92, null, null);
        Long automatischNewsletter = altbestand("auto-news", false, true, null, null, null);
        Long posteingang = altbestand("posteingang", false, false, 5, null, null);
        Long ohneDatum = altbestand("ohne-datum", false, false, 5, null, null);
        jdbc.update("UPDATE email SET processed_at = NULL, sent_at = NULL WHERE id = ?", ohneDatum);
        long vorher = anzahlMails();

        migrationAusfuehren();

        assertThat(einordnung(spamVonHand)).containsEntry("kategorie", "SPAM").containsEntry("quelle", "HAND");
        assertThat(einordnung(hamNewsletter)).containsEntry("kategorie", "NEWSLETTER").containsEntry("quelle", "HAND");
        assertThat(einordnung(hamAusSpam)).as("„Kein Spam“ von Hand schlägt das alte is_spam")
                .containsEntry("kategorie", "POSTEINGANG").containsEntry("quelle", "HAND");
        assertThat(einordnung(stillerHam)).containsEntry("kategorie", "POSTEINGANG")
                .containsEntry("quelle", "AUTOMATISCH");
        assertThat(einordnung(zugeordneterSpam)).as("zugeordnet wird nie Spam")
                .containsEntry("kategorie", "POSTEINGANG").containsEntry("quelle", "SCHUTZ");
        assertThat(einordnung(automatischSpam)).containsEntry("kategorie", "SPAM")
                .containsEntry("quelle", "AUTOMATISCH").containsEntry("belege", "ALTBESTAND,PUNKTE_92");
        assertThat(einordnung(automatischNewsletter)).containsEntry("kategorie", "NEWSLETTER")
                .containsEntry("belege", "ALTBESTAND");
        assertThat(einordnung(posteingang)).containsEntry("kategorie", "POSTEINGANG");
        assertThat(eingeordnetAm(posteingang)).isEqualTo(VERARBEITET);
        assertThat(eingeordnetAm(ohneDatum)).as("Rückfall now()").isNotNull();

        assertThat(urteil(spamVonHand)).containsEntry("urteil", "SPAM").containsEntry("quelle", "HAND");
        assertThat(urteil(hamNewsletter)).containsEntry("urteil", "KEIN_SPAM").containsEntry("quelle", "HAND");
        assertThat(urteil(stillerHam)).containsEntry("urteil", "KEIN_SPAM").containsEntry("quelle", "STILL");
        assertThat(anzahlUrteile(automatischSpam)).as("ohne altes Urteil kein neues").isZero();

        assertThat(spalteVorhanden("is_spam")).as("leere Hülle, nur damit V443 erneut laufen kann").isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM email WHERE is_spam IS NOT NULL", Long.class))
                .as("alte Spam-Werte sind weg").isZero();
        assertThat(jdbc.queryForObject("SELECT is_nullable FROM information_schema.columns WHERE table_schema = "
                + "current_schema() AND table_name = 'email' AND column_name = 'is_spam'", String.class))
                .isEqualTo("YES");
        assertThat(spalteVorhanden("is_newsletter")).isFalse();
        assertThat(spalteVorhanden("spam_score")).isFalse();
        assertThat(spalteVorhanden("bayes_score")).isFalse();
        assertThat(spalteVorhanden("user_spam_verdict")).as("bleibt stehen, wird nur nicht mehr geschrieben").isTrue();
        assertThat(indexVorhanden("idx_email_spam_offen")).isFalse();
        assertThat(indexVorhanden("idx_email_einordnung_spam_offen")).isTrue();
        assertThat(indexVorhanden("idx_email_einordnung_newsletter_offen")).isTrue();
        assertThat(anzahlMails()).as("nichts gelöscht").isEqualTo(vorher);
    }

    @Test
    void zweiterLaufAendertNichts() {
        alteSpaltenWiederAnlegen();
        Long spamVonHand = altbestand("zweit-spam", true, false, 97, "SPAM", null);
        Long stillerHam = altbestand("zweit-still", false, false, 3, "HAM_IMPLICIT", null);
        migrationAusfuehren();
        Map<String, Object> vorher = einordnung(spamVonHand);
        Map<String, Object> urteilVorher = urteil(stillerHam);

        migrationAusfuehren();

        assertThat(einordnung(spamVonHand)).isEqualTo(vorher);
        assertThat(urteil(stillerHam)).isEqualTo(urteilVorher);
        assertThat(anzahlUrteile(spamVonHand)).isEqualTo(1);
    }

    @Test
    void stillesUrteilDoppeltEingefuegtOhneFehler() {
        Email email = new Email();
        email.setMessageId("<still-pg" + MARKE);
        email.setFromAddress("max.mustermann@example.com");
        email.setDirection(EmailDirection.IN);
        Long id = emails.saveAndFlush(email).getId();

        assertThat(urteile.urteileStillFallsOhneUrteil(id, VERARBEITET)).isEqualTo(1);
        assertThat(urteile.urteileStillFallsOhneUrteil(id, VERARBEITET)).as("ON CONFLICT DO NOTHING").isZero();
        assertThat(anzahlUrteile(id)).isEqualTo(1);
    }

    private void alteSpaltenWiederAnlegen() {
        jdbc.execute("ALTER TABLE email DROP COLUMN IF EXISTS is_spam");
        jdbc.execute("ALTER TABLE email ADD COLUMN is_spam BOOLEAN NOT NULL DEFAULT FALSE");
        jdbc.execute("ALTER TABLE email ADD COLUMN IF NOT EXISTS is_newsletter BOOLEAN NOT NULL DEFAULT FALSE");
        jdbc.execute("ALTER TABLE email ADD COLUMN IF NOT EXISTS spam_score INTEGER");
        jdbc.execute("ALTER TABLE email ADD COLUMN IF NOT EXISTS bayes_score DOUBLE PRECISION");
    }

    /** Mail wie vor V465: alte Spalten gesetzt, Einordnung leer. */
    private Long altbestand(String name, boolean spam, boolean newsletter, Integer punkte, String urteil,
            Long steuerberaterId) {
        Email email = new Email();
        email.setMessageId("<" + name + MARKE);
        email.setFromAddress("max.mustermann@example.com");
        email.setDirection(EmailDirection.IN);
        email.setSentAt(VERARBEITET.minusHours(1));
        Long id = emails.saveAndFlush(email).getId();
        jdbc.update("UPDATE email SET is_spam = ?, is_newsletter = ?, spam_score = ?, user_spam_verdict = ?, "
                + "steuerberater_id = ?, processed_at = ?, einordnung_kategorie = NULL, einordnung_quelle = NULL, "
                + "einordnung_belege = NULL, eingeordnet_am = NULL WHERE id = ?",
                spam, newsletter, punkte, urteil, steuerberaterId, VERARBEITET, id);
        return id;
    }

    private void migrationAusfuehren() {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(new ClassPathResource(MIGRATION));
        populator.setSeparator(org.springframework.jdbc.datasource.init.ScriptUtils.EOF_STATEMENT_SEPARATOR);
        populator.execute(jdbc.getDataSource());
    }

    private Map<String, Object> einordnung(Long id) {
        return jdbc.queryForMap("SELECT einordnung_kategorie AS kategorie, einordnung_quelle AS quelle, "
                + "einordnung_belege AS belege FROM email WHERE id = ?", id);
    }

    private LocalDateTime eingeordnetAm(Long id) {
        return jdbc.queryForObject("SELECT eingeordnet_am FROM email WHERE id = ?", LocalDateTime.class, id);
    }

    private Map<String, Object> urteil(Long id) {
        return jdbc.queryForMap("SELECT urteil, quelle, erstellt_am FROM spam_urteil WHERE email_id = ?", id);
    }

    private long anzahlUrteile(Long id) {
        Long anzahl = jdbc.queryForObject("SELECT count(*) FROM spam_urteil WHERE email_id = ?", Long.class, id);
        return anzahl == null ? 0 : anzahl;
    }

    private long anzahlMails() {
        Long anzahl = jdbc.queryForObject("SELECT count(*) FROM email WHERE message_id LIKE ?", Long.class,
                "%" + MARKE);
        return anzahl == null ? 0 : anzahl;
    }

    private boolean spalteVorhanden(String spalte) {
        Long anzahl = jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_schema = "
                + "current_schema() AND table_name = 'email' AND column_name = ?", Long.class, spalte);
        return anzahl != null && anzahl > 0;
    }

    private boolean indexVorhanden(String name) {
        Long anzahl = jdbc.queryForObject("SELECT count(*) FROM pg_indexes WHERE schemaname = current_schema() "
                + "AND indexname = ?", Long.class, name);
        return anzahl != null && anzahl > 0;
    }
}
