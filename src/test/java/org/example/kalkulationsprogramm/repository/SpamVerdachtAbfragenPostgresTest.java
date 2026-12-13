package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungQuelle;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * „Vielleicht Spam“ gegen echtes PostgreSQL (Issue #387): Posteingangs-Filter, Zähler der
 * Spam-Auswertung und der Anzeigename aus V467. Läuft nur mit {@code -Dkompat.db.url=…}. Nur Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class SpamVerdachtAbfragenPostgresTest {

    private static final String MARKE = "@verdacht-pg.example>";
    private static final LocalDateTime JETZT = LocalDateTime.of(2026, 12, 13, 10, 0);

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired EmailRepository emails;
    @Autowired SpamUrteilRepository urteile;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM email WHERE message_id LIKE ?", "%" + MARKE);
    }

    private Email mail(String name) {
        Email e = new Email();
        e.setMessageId("<" + name + MARKE);
        e.setFromAddress("info@xyz-shop.example");
        e.setFromAnzeigename("Sparkasse Kundenservice");
        e.setSubject("Test " + name);
        e.setDirection(EmailDirection.IN);
        e.setSentAt(JETZT);
        return e;
    }

    @Test
    void verdachtFilterUndZaehler() {
        long offenVorher = emails.zaehleVielleichtSpamOffen();
        long automatischVorher = emails.zaehleAutomatischSpamAb(JETZT.minusDays(1));

        Email verdacht = emails.saveAndFlush(EinordnungTestHilfe.setzeVerdacht(mail("verdacht"),
                "VERDACHT_ABSENDERNAME,PUNKTE_10"));
        emails.saveAndFlush(EinordnungTestHilfe.setzeKategorie(mail("normal"), EinordnungKategorie.POSTEINGANG));
        emails.saveAndFlush(EinordnungTestHilfe.setzeKategorie(mail("spam"), EinordnungKategorie.SPAM,
                EinordnungQuelle.AUTOMATISCH, JETZT));

        assertThat(emails.findInboxMitVerdacht()).extracting(Email::getId).contains(verdacht.getId())
                .allSatisfy(id -> assertThat(emails.findById(id)).get()
                        .satisfies(e -> assertThat(e.getEinordnung().hatVerdacht()).isTrue()));
        assertThat(emails.zaehleVielleichtSpamOffen()).isEqualTo(offenVorher + 1);
        assertThat(emails.zaehleAutomatischSpamAb(JETZT.minusDays(1))).isEqualTo(automatischVorher + 1);
        assertThat(emails.findById(verdacht.getId())).get()
                .extracting(Email::getFromAnzeigename).isEqualTo("Sparkasse Kundenservice");
        assertThat(urteile.zaehleAb(
                org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.UrteilQuelle.HAND,
                org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.SpamUrteilArt.SPAM,
                JETZT.plusYears(10))).isZero();
    }

    @Test
    void zaehlerZaehltGenauDieMailsDerVerdachtsListe() {
        long offenVorher = emails.zaehleVielleichtSpamOffen();
        long listeVorher = emails.findInboxMitVerdacht().size();

        Email offen = emails.saveAndFlush(EinordnungTestHilfe.setzeVerdacht(mail("offen"), "VERDACHT_UNKLAR,PUNKTE_55"));
        Email anfrage = EinordnungTestHilfe.setzeVerdacht(mail("anfrage"), "VERDACHT_UNKLAR,PUNKTE_55");
        anfrage.setPotentialInquiry(true);
        emails.saveAndFlush(anfrage);
        Email gesendet = EinordnungTestHilfe.setzeVerdacht(mail("gesendet"), "VERDACHT_UNKLAR,PUNKTE_55");
        gesendet.setDirection(EmailDirection.OUT);
        emails.saveAndFlush(gesendet);

        assertThat(emails.findInboxMitVerdacht()).extracting(Email::getId).contains(offen.getId())
                .hasSize((int) listeVorher + 1);
        assertThat(emails.zaehleVielleichtSpamOffen()).isEqualTo(offenVorher + 1);
    }

    @Test
    void teilindexIstDa() {
        Integer anzahl = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pg_indexes WHERE indexname = 'idx_email_spam_verdacht'", Integer.class);
        assertThat(anzahl).isEqualTo(1);
    }
}
