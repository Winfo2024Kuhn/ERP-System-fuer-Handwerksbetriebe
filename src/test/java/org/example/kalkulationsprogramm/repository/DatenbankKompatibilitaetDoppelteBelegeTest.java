package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import jakarta.persistence.EntityManager;

/**
 * Doppelte Belege und alte {@code urn:}-Nummern auf echtem PostgreSQL: der Zeilenvergleich mit
 * {@code IN} in {@code findAllDuplicates}, der blockweise Nachlauf, das gezielte Ersetzen der Nummer
 * und {@code SELECT DISTINCT … ORDER BY} bei den Mail-Anhängen.
 *
 * <p>Läuft auf dem echten, von Flyway migrierten Schema in einer zurückgerollten Transaktion. In der CI
 * teilen sich alle {@code DatenbankKompatibilitaet*Test} eine Datenbank: Deshalb legt der Test seinen
 * eigenen Lieferanten an und wertet nur dessen Zeilen aus. Nur Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetDoppelteBelegeTest {

    private static final String PROFIL = "urn:cen.eu:en16931:2017";
    private static final String PROFIL_GROSS = "URN:cen.eu:en16931:2017";

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired
    LieferantDokumentRepository dokumente;

    @Autowired
    LieferantGeschaeftsdokumentRepository geschaeftsdokumente;

    @Autowired
    EmailAttachmentRepository anhaenge;

    @Autowired
    EntityManager em;

    private Lieferanten lieferant;

    @BeforeEach
    void vorbereiten() {
        lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster GmbH " + UUID.randomUUID());
        em.persist(lieferant);
    }

    @Test
    @DisplayName("Doppel nur bei gleicher Art und echter Nummer, das älteste zuerst")
    void findetNurEchteDoppel() {
        beleg(LieferantDokumentTyp.LIEFERSCHEIN, "RE-KOMPAT-493");
        LieferantDokument erste = beleg(LieferantDokumentTyp.RECHNUNG, "RE-KOMPAT-493");
        LieferantDokument zweite = beleg(LieferantDokumentTyp.RECHNUNG, "RE-KOMPAT-493");
        for (String keineNummer : new String[] { PROFIL, PROFIL_GROSS, "", "  ", null }) {
            beleg(LieferantDokumentTyp.RECHNUNG, keineNummer);
            beleg(LieferantDokumentTyp.RECHNUNG, keineNummer);
        }
        em.flush();

        List<Object[]> eigene = geschaeftsdokumente.findAllDuplicates().stream()
                .filter(zeile -> lieferant.getId().equals(((Number) zeile[2]).longValue()))
                .toList();

        assertThat(eigene).extracting(zeile -> ((Number) zeile[0]).longValue())
                .containsExactly(erste.getId(), zweite.getId());
        assertThat(eigene).allSatisfy(zeile -> {
            assertThat(zeile[1]).isEqualTo("RE-KOMPAT-493");
            assertThat(zeile[3]).isEqualTo(lieferant.getLieferantenname());
            assertThat(zeile[4]).isEqualTo("RECHNUNG");
        });
    }

    @Test
    @DisplayName("Alte urn:-Nummern: blockweise ab einer ID, in beiden Schreibweisen, nur mit vermerkter XML")
    void findetProfilkennungenBlockweise() {
        LieferantDokument davor = beleg(LieferantDokumentTyp.RECHNUNG, "RE-KOMPAT-493");
        davor.setOriginalXmlDateiname("uuid_davor.xml");
        LieferantDokument klein = beleg(LieferantDokumentTyp.RECHNUNG, PROFIL);
        klein.setOriginalXmlDateiname("uuid_klein.xml");
        beleg(LieferantDokumentTyp.RECHNUNG, PROFIL);
        LieferantDokument gross = beleg(LieferantDokumentTyp.RECHNUNG, PROFIL_GROSS);
        gross.setOriginalXmlDateiname("uuid_gross.xml");
        em.flush();

        // Ab der eigenen ersten ID: Ältere Zeilen anderer Tests bleiben draußen
        assertThat(dokumente.findIdsMitProfilkennungAlsNummer(davor.getId(), PageRequest.of(0, 1)))
                .containsExactly(klein.getId());
        assertThat(dokumente.findIdsMitProfilkennungAlsNummer(klein.getId(), PageRequest.of(0, 1)))
                .containsExactly(gross.getId());
        assertThat(dokumente.findIdsMitProfilkennungAlsNummer(gross.getId(), PageRequest.of(0, 1))).isEmpty();
    }

    @Test
    @DisplayName("Nummer ersetzen: nur bei diesem Beleg und nur, solange die alte Nummer noch dasteht")
    void ersetztNurPassendeNummer() {
        LieferantDokument beleg = beleg(LieferantDokumentTyp.RECHNUNG, PROFIL);
        LieferantDokument anderer = beleg(LieferantDokumentTyp.RECHNUNG, PROFIL);
        em.flush();

        assertThat(geschaeftsdokumente.ersetzeDokumentNummer(beleg.getId(), "RE-ANDERS", "RE-KOMPAT-493")).isZero();
        assertThat(nummer(beleg)).isEqualTo(PROFIL);
        assertThat(geschaeftsdokumente.ersetzeDokumentNummer(beleg.getId(), PROFIL, "RE-KOMPAT-493")).isEqualTo(1);
        assertThat(nummer(beleg)).isEqualTo("RE-KOMPAT-493");
        assertThat(nummer(anderer)).isEqualTo(PROFIL);
    }

    @Test
    @DisplayName("Mails zum Anhang eines Belegs: jede einmal, aufsteigend, nur mit diesem Dateinamen")
    void findetMailsZumAnhang() {
        LieferantDokument beleg = beleg(LieferantDokumentTyp.RECHNUNG, "RE-KOMPAT-493");
        LieferantDokument anderer = beleg(LieferantDokumentTyp.RECHNUNG, "RE-KOMPAT-494");
        Email erste = email();
        Email zweite = email();
        Email dritte = email();
        anhang(zweite, beleg, "uuid_re.xml");
        anhang(erste, beleg, "uuid_re.xml");
        anhang(erste, beleg, "uuid_re.xml");
        anhang(dritte, beleg, "uuid_anders.xml");
        anhang(dritte, anderer, "uuid_re.xml");
        em.flush();

        assertThat(anhaenge.findEmailIdsZuAnhangDesDokuments(beleg.getId(), "uuid_re.xml"))
                .containsExactly(erste.getId(), zweite.getId());
    }

    private String nummer(LieferantDokument beleg) {
        return (String) em.createNativeQuery("SELECT dokument_nummer FROM lieferant_geschaeftsdokument WHERE id = :id")
                .setParameter("id", beleg.getId())
                .getSingleResult();
    }

    private LieferantDokument beleg(LieferantDokumentTyp typ, String nummer) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setLieferant(lieferant);
        dokument.setTyp(typ);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer(nummer);
        dokument.setGeschaeftsdaten(daten);
        em.persist(dokument);
        return dokument;
    }

    private Email email() {
        Email email = new Email();
        email.setMessageId("kompat-493-" + UUID.randomUUID() + "@example.com");
        email.setDirection(EmailDirection.IN);
        em.persist(email);
        return email;
    }

    private void anhang(Email email, LieferantDokument beleg, String gespeicherterName) {
        EmailAttachment anhang = new EmailAttachment();
        anhang.setEmail(email);
        anhang.setOriginalFilename("rechnung.xml");
        anhang.setStoredFilename(gespeicherterName);
        anhang.setLieferantDokument(beleg);
        em.persist(anhang);
    }
}
