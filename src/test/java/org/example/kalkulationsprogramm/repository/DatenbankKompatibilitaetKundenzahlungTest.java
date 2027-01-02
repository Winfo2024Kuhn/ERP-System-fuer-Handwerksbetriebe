package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.kundenzahlung.Barstorno;
import org.example.kalkulationsprogramm.service.kundenzahlung.KundenzahlungService;
import org.example.kalkulationsprogramm.service.kundenzahlung.TestKundenzahlung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import jakarta.persistence.EntityManager;

/**
 * V495 auf echtem PostgreSQL: Die Zahlung merkt sich ihren Kassenbeleg, zieht bei seiner Korrektur mit und hält ihn
 * beim Löschen nicht fest (kein Fremdschlüssel). Eigene Zeilen in einer zurückgerollten Transaktion, nur Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayStartSetupConfig.class)
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetKundenzahlungTest {

    private static final LocalDate TAG = LocalDate.of(2026, 6, 10);

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired private ProjektDokumentRepository posten;
    @Autowired private KundenzahlungProtokollRepository protokoll;
    @Autowired private EntityManager em;

    @Test
    @DisplayName("Zahlung und Kassenbeleg bleiben verbunden, der Beleg lässt sich trotzdem löschen")
    void zahlungMerktSichIhrenKassenbeleg() {
        KundenzahlungService zahlungen = TestKundenzahlung.service(posten, protokoll);
        ProjektGeschaeftsdokument rechnung = rechnung();
        em.persist(rechnung);
        Beleg beleg = new Beleg();
        beleg.setBelegKategorie(BelegKategorie.KASSE_EINNAHME);
        beleg.setStatus(BelegStatus.VALIDIERT);
        beleg.setBelegDatum(TAG);
        beleg.setBetragBrutto(new BigDecimal("1190.00"));
        beleg.setOriginalDateiname("einnahme.pdf");
        beleg.setGespeicherterDateiname("kompat-einnahme.pdf");
        beleg.setAusgangsrechnungId(rechnung.getId());
        em.persist(beleg);
        em.flush();

        zahlungen.bucheBar(rechnung, beleg, false, null);
        beleg.setBetragBrutto(new BigDecimal("1166.20"));
        assertThat(zahlungen.zieheBarzahlungNach(beleg, false, null)).isTrue();
        em.flush();
        em.clear();

        ProjektGeschaeftsdokument gelesen = em.find(ProjektGeschaeftsdokument.class, rechnung.getId());
        assertThat(gelesen.getKassenbelegId()).isEqualTo(beleg.getId());
        assertThat(gelesen.getBezahltAm()).isEqualTo(TAG);
        assertThat(gelesen.getGezahltBrutto()).isEqualByComparingTo("1166.20");
        assertThat(gelesen.getAbzugBrutto()).isEqualByComparingTo("23.80");
        assertThat(gelesen.getAbzugArt()).isEqualTo(KundenabzugArt.SKONTO);

        em.createNativeQuery("DELETE FROM beleg WHERE id = :id").setParameter("id", beleg.getId()).executeUpdate();
        assertThat(zahlungen.nimmBarzahlungZurueck(beleg, null, null).art()).isEqualTo(Barstorno.Art.WIEDER_OFFEN);
        em.flush();
        em.clear();

        gelesen = em.find(ProjektGeschaeftsdokument.class, rechnung.getId());
        assertThat(gelesen.isBezahlt()).isFalse();
        assertThat(gelesen.getKassenbelegId()).isNull();
        assertThat(((Number) em.createNativeQuery("SELECT COUNT(*) FROM kundenzahlung_protokoll WHERE rechnung_id = :id")
                .setParameter("id", rechnung.getId()).getSingleResult()).longValue()).isEqualTo(3);
    }

    private static ProjektGeschaeftsdokument rechnung() {
        ProjektGeschaeftsdokument rechnung = new ProjektGeschaeftsdokument();
        String nummer = "RE-KOMPAT-" + UUID.randomUUID();
        rechnung.setDokumentid(nummer);
        rechnung.setOriginalDateiname(nummer + ".pdf");
        rechnung.setGespeicherterDateiname(nummer + ".pdf");
        rechnung.setDokumentGruppe(DokumentGruppe.GESCHAEFTSDOKUMENTE);
        rechnung.setGeschaeftsdokumentart("Rechnung");
        rechnung.setRechnungsdatum(TAG.minusDays(9));
        rechnung.setFaelligkeitsdatum(TAG.plusDays(21));
        rechnung.setBruttoBetrag(new BigDecimal("1190.00"));
        rechnung.setSkontoProzent(new BigDecimal("2"));
        rechnung.setSkontoTage(10);
        return rechnung;
    }
}
