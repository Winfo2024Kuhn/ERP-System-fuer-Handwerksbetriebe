package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Kategorie;
import org.example.kalkulationsprogramm.domain.LieferantRolle;
import org.example.kalkulationsprogramm.service.AufschlagService;
import org.example.kalkulationsprogramm.service.AufschlagService.Aenderungen;
import org.example.kalkulationsprogramm.service.AufschlagService.KategorieAenderung;
import org.example.kalkulationsprogramm.service.AufschlagService.KategorieZeile;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import jakarta.persistence.EntityManager;

/** Die Aufschläge aller Kategorien kommen aus einer Abfrage und zeigen nach dem Speichern sofort den neuen Stand. */
@DataJpaTest
@Import(AufschlagService.class)
class KategorieAufschlagZeilenTest {

    @Autowired private KategorieRepository kategorien;
    @Autowired private AufschlagService service;
    @Autowired private EntityManager entityManager;
    @MockitoBean private SystemSettingsService einstellungen;

    private Integer stahl;
    private Integer rohre;
    private Integer alu;

    @BeforeEach
    void setUp() {
        Kategorie hauptordner = kategorie("Stahl", null, "25.00");
        stahl = hauptordner.getId();
        rohre = kategorie("Rohre", hauptordner, null).getId();
        alu = kategorie("Alu", null, "0.00").getId();
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void hauptordnerOhneElternSindDabei() {
        assertThat(kategorien.findAlleAufschlagZeilen()).containsExactlyInAnyOrder(
                new KategorieAufschlagZeile(stahl, null, "Stahl", new BigDecimal("25.00")),
                new KategorieAufschlagZeile(rohre, stahl, "Rohre", null),
                new KategorieAufschlagZeile(alu, null, "Alu", new BigDecimal("0.00")));
    }

    @Test
    void dieUebersichtBrauchtNurEineAbfrage() {
        Statistics statistik = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistik.setStatisticsEnabled(true);
        statistik.clear();
        try {
            assertThat(service.uebersicht().kategorien()).hasSize(3);
            assertThat(statistik.getPrepareStatementCount()).isEqualTo(1);
        } finally {
            statistik.setStatisticsEnabled(false);
        }
    }

    @Test
    void dieAntwortNachDemSpeichernEnthaeltDieNeuenWerte() {
        var antwort = service.speichere(new Aenderungen(null,
                List.of(new KategorieAenderung(stahl, null), new KategorieAenderung(rohre, new BigDecimal("12.5")))));

        assertThat(antwort.kategorien()).containsExactly(
                new KategorieZeile(alu, null, "Alu", new BigDecimal("0.00")),
                new KategorieZeile(rohre, stahl, "Rohre", new BigDecimal("12.50")),
                new KategorieZeile(stahl, null, "Stahl", null));
    }

    private Kategorie kategorie(String name, Kategorie eltern, String prozent) {
        Kategorie k = new Kategorie();
        k.setBeschreibung(name);
        k.setParentKategorie(eltern);
        k.setVerkaufsaufschlagProzent(prozent == null ? null : new BigDecimal(prozent));
        k.setTypischeRollen(Set.of(LieferantRolle.values()[0]));
        entityManager.persist(k);
        return k;
    }
}
