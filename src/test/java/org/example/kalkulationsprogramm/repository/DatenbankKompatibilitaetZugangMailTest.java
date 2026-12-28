package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageZugangMail;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import jakarta.persistence.EntityManager;

/**
 * V484 auf echtem PostgreSQL: höchstens eine wartende Mail je Anfrage und Adresse, sie verschwindet mit der Anfrage
 * und mit den Daten des Kunden. Zurückgerollte Transaktion, eigene Zeilen, nur Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetZugangMailTest {

    /** Weit zurück, damit andere Zeilen der geteilten Datenbank nicht dazwischenliegen. */
    private static final Instant FAELLIG = Instant.parse("2001-01-01T10:00:00.123456Z");

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired
    AnfrageZugangMailRepository mails;

    @Autowired
    EntityManager em;

    private Kunde kunde;
    private Anfrage anfrage;
    private Mitarbeiter mitarbeiter;

    @BeforeEach
    void setUp() {
        kunde = new Kunde();
        kunde.setKundennummer("KOMPAT-484");
        kunde.setName("Max Mustermann");
        em.persist(kunde);
        mitarbeiter = new Mitarbeiter();
        mitarbeiter.setVorname("Erika");
        mitarbeiter.setNachname("Musterfrau");
        em.persist(mitarbeiter);
        anfrage = neueAnfrage();
    }

    private Anfrage neueAnfrage() {
        Anfrage neu = new Anfrage();
        neu.setKunde(kunde);
        neu.setBauvorhaben("Demo-Zugang");
        neu.setAnlegedatum(LocalDate.of(2026, 12, 28));
        em.persist(neu);
        return neu;
    }

    private AnfrageZugangMail lege(Anfrage zu, String email, Instant wann) {
        AnfrageZugangMail mail = new AnfrageZugangMail();
        mail.setAnfrageId(zu.getId());
        mail.setMitarbeiterId(mitarbeiter.getId());
        mail.setEmail(email);
        mail.setBetreff("Dein Zugang");
        mail.setHtml("<p>" + "ä".repeat(50_000) + "</p>");
        mail.setNaechsterVersuch(wann);
        return mails.saveAndFlush(mail);
    }

    @Test
    void speichertLangenTextUndFindetFaellige() {
        AnfrageZugangMail spaeter = lege(anfrage, "erika@example.com", FAELLIG.plusSeconds(60));
        AnfrageZugangMail faellig = lege(anfrage, "Max@example.com", FAELLIG);
        em.clear();

        assertThat(mails.findTop20ByNaechsterVersuchLessThanEqualOrderByNaechsterVersuchAscIdAsc(FAELLIG))
                .extracting(AnfrageZugangMail::getId).contains(faellig.getId()).doesNotContain(spaeter.getId());
        AnfrageZugangMail gelesen = mails.findById(faellig.getId()).orElseThrow();
        assertThat(gelesen.getHtml()).hasSize(50_007);
        assertThat(gelesen.getNaechsterVersuch()).isEqualTo(FAELLIG.truncatedTo(ChronoUnit.MICROS));
    }

    @Test
    void jeAnfrageUndAdresseNurEine() {
        lege(anfrage, "max@example.com", FAELLIG);
        lege(neueAnfrage(), "max@example.com", FAELLIG);

        assertThatThrownBy(() -> lege(anfrage, "MAX@example.com", FAELLIG))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void loeschenJeAnfrageUndUeberAlleAnfragen() {
        Anfrage zweite = neueAnfrage();
        lege(anfrage, "Max@example.com", FAELLIG);
        lege(anfrage, "erika@example.com", FAELLIG);
        lege(zweite, "max@example.com", FAELLIG);

        assertThat(mails.loesche(anfrage.getId(), "max@example.com")).isEqualTo(1);
        assertThat(mails.findByAnfrageId(zweite.getId())).hasSize(1);

        lege(anfrage, "max@example.com", FAELLIG);
        assertThat(mails.loescheAlleAn("MAX@example.com")).isEqualTo(2);
        em.clear();
        assertThat(mails.findByAnfrageId(anfrage.getId())).extracting(AnfrageZugangMail::getEmail)
                .containsExactly("erika@example.com");
    }

    @Test
    void verschwindetMitDerAnfrageUndMitDenKundendaten() {
        Anfrage zweite = neueAnfrage();
        lege(anfrage, "max@example.com", FAELLIG);
        lege(zweite, "max@example.com", FAELLIG);

        em.createNativeQuery("DELETE FROM anfrage WHERE id = :id").setParameter("id", anfrage.getId()).executeUpdate();
        em.clear();
        assertThat(mails.findByAnfrageId(anfrage.getId())).isEmpty();

        assertThat(mails.loescheAlleVonKunde(kunde.getId())).isEqualTo(1);
    }
}
