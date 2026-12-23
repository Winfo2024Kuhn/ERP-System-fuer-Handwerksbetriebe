package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.example.kalkulationsprogramm.config.FlywayStartSetupConfig;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektArt;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.service.steuer.Nettopreise;
import org.example.kalkulationsprogramm.service.steuer.SteuerartErmittlung;
import org.junit.jupiter.api.BeforeEach;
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
 * Die Sammelabfragen hinter den Nettopreisen auf echtem PostgreSQL: Reihenfolge, Vorgänger, Storno und
 * das Nachladen der Positionen nur bei fehlendem Betrag.
 *
 * <p>Läuft in einer zurückgerollten Transaktion auf dem von Flyway migrierten Schema und fragt nur die
 * selbst angelegten IDs ab. Nur Dummy-Daten.
 */
@DataJpaTest(showSql = false, properties = { "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true", "spring.flyway.baseline-on-migrate=true", "spring.flyway.out-of-order=true",
        "spring.flyway.validate-on-migrate=false", "spring.jpa.show-sql=false" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ FlywayStartSetupConfig.class, SteuerartErmittlung.class, Nettopreise.class })
@EnabledIfSystemProperty(named = "kompat.db.url", matches = "jdbc:postgresql:.*")
class DatenbankKompatibilitaetNettopreiseTest {

    private static final String POSITIONEN = "{\"blocks\":[]}";

    @DynamicPropertySource
    static void datenbank(DynamicPropertyRegistry r) {
        KompatibilitaetsDatenbank.eintragen(r);
    }

    @Autowired AusgangsGeschaeftsDokumentRepository dokumente;
    @Autowired Nettopreise nettopreise;
    @Autowired EntityManager em;

    private final String kennung = UUID.randomUUID().toString().substring(0, 8);
    private Projekt projekt;
    private Anfrage anfrage;
    private int laufend;

    @BeforeEach
    void setUp() {
        projekt = new Projekt();
        projekt.setBauvorhaben("Geländer " + kennung);
        projekt.setAuftragsnummer("A-" + kennung);
        projekt.setAnlegedatum(LocalDate.of(2026, 12, 1));
        projekt.setBruttoPreis(new BigDecimal("1190.00"));
        projekt.setBezahlt(false);
        projekt.setAbgeschlossen(false);
        projekt.setProjektArt(ProjektArt.values()[0]);
        em.persist(projekt);
        anfrage = new Anfrage();
        anfrage.setBauvorhaben("Geländer " + kennung);
        anfrage.setAnlegedatum(LocalDate.of(2026, 12, 1));
        em.persist(anfrage);
    }

    private AusgangsGeschaeftsDokument lege(AusgangsGeschaeftsDokumentTyp typ, AusgangsGeschaeftsDokument vorgaenger,
            Steuerart art, String netto, String brutto) {
        AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
        dokument.setDokumentNummer("KU-" + kennung + "-" + ++laufend);
        dokument.setTyp(typ);
        // Datum läuft absichtlich rückwärts: Sortiert wird nach ID
        dokument.setDatum(LocalDate.of(2026, 12, 28).minusDays(laufend));
        dokument.setVorgaenger(vorgaenger);
        dokument.setProjekt(projekt);
        dokument.wendeSteuerartAn(art);
        dokument.setBetragNetto(netto == null ? null : new BigDecimal(netto));
        dokument.setBetragBrutto(brutto == null ? null : new BigDecimal(brutto));
        dokument.setPositionenJson(POSITIONEN);
        em.persist(dokument);
        return dokument;
    }

    private BigDecimal netto(String brutto) {
        em.flush();
        em.clear();
        return nettopreise.fuerProjekte(List.of(projekt.getId())).fuer(projekt.getId(), new BigDecimal(brutto));
    }

    @Test
    @DisplayName("Zeilen kommen nach ID sortiert, mit Vorgänger, Storno-Kennzeichen und Positionen nur ohne Betrag")
    void zeilenJeProjekt() {
        AusgangsGeschaeftsDokument angebot = lege(AusgangsGeschaeftsDokumentTyp.ANGEBOT, null, Steuerart.REGEL,
                null, null);
        angebot.setProjekt(null);
        angebot.setAnfrage(anfrage);
        AusgangsGeschaeftsDokument ab = lege(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, angebot,
                Steuerart.REGEL, "1000.00", "1190.00");
        AusgangsGeschaeftsDokument storniert = lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, ab,
                Steuerart.KLEINUNTERNEHMER, "500.00", "500.00");
        storniert.setStorniert(true);
        em.flush();
        em.clear();

        List<PreisDokumentZeile> jeProjekt = dokumente.findePreisDokumenteJeProjekt(List.of(projekt.getId(), -1L));

        assertThat(jeProjekt).extracting(PreisDokumentZeile::id).containsExactly(ab.getId(), storniert.getId());
        assertThat(jeProjekt).extracting(PreisDokumentZeile::bezugId).containsOnly(projekt.getId());
        assertThat(jeProjekt).extracting(PreisDokumentZeile::storniert).containsExactly(false, true);
        assertThat(jeProjekt).extracting(PreisDokumentZeile::positionenJson).containsOnlyNulls();
        PreisDokumentZeile zeile = jeProjekt.getFirst();
        // Der Vorgänger hängt nur an der Anfrage und steht trotzdem mit Typ in der Zeile
        assertThat(zeile.vorgaengerId()).isEqualTo(angebot.getId());
        assertThat(zeile.vorgaengerTyp()).isEqualTo(AusgangsGeschaeftsDokumentTyp.ANGEBOT);
        assertThat(zeile.steuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(zeile.mwstSatz()).isEqualByComparingTo("0.19");

        List<PreisDokumentZeile> jeAnfrage = dokumente.findePreisDokumenteJeAnfrage(List.of(anfrage.getId()));
        assertThat(jeAnfrage).singleElement().satisfies(a -> {
            assertThat(a.id()).isEqualTo(angebot.getId());
            assertThat(a.vorgaengerId()).isNull();
            assertThat(a.positionenJson()).isEqualTo(POSITIONEN);
        });
    }

    @Test
    @DisplayName("Das Netto kommt vom Dokument, das den Preis bestimmt; Stornierte zählen nicht")
    void nettoVomBestimmendenDokument() {
        AusgangsGeschaeftsDokument ab = lege(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, null,
                Steuerart.REGEL, "1000.00", "1190.00");
        lege(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, ab, Steuerart.KLEINUNTERNEHMER, "500.00", "500.00");
        assertThat(netto("1190.00")).isEqualByComparingTo("1000.00");

        AusgangsGeschaeftsDokument falsch = lege(AusgangsGeschaeftsDokumentTyp.RECHNUNG, null,
                Steuerart.KLEINUNTERNEHMER, "1190.00", "1190.00");
        falsch.setStorniert(true);
        assertThat(netto("1190.00")).isEqualByComparingTo("1000.00");
    }
}
