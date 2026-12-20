package org.example.kalkulationsprogramm.service.preisuebernahme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.LieferantenArtikelPreise;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import jakarta.persistence.EntityManager;

/**
 * Einmaliger Nachlauf über die gespeicherten Belege ab dem 16.08.2026 gegen H2 mit der echten
 * Preisübernahme: älteste zuerst, der neueste Preis bleibt stehen, ein zweiter Lauf schreibt nichts.
 */
@DataJpaTest
@Import({ PreisUebernahmeNachlauf.class, BelegPreisUebernahme.class, PreisUebernahmeService.class })
class PreisUebernahmeNachlaufTest {

    @Autowired private PreisUebernahmeNachlauf nachlauf;
    @Autowired private EntityManager em;
    @MockitoBean private AusgewiesenerBelegTyp ausgewiesenerBelegTyp;

    private PreisBelegTestdaten daten;
    private Lieferanten lieferant;
    private Artikel flachstahl;

    @BeforeEach
    void setUp() {
        daten = new PreisBelegTestdaten(em);
        lieferant = daten.lieferant("Muster Stahl KG");
        flachstahl = daten.artikel("Flachstahl 50x5", Verrechnungseinheit.KILOGRAMM);
        daten.preis(flachstahl, lieferant, "4711", "2.00", LocalDate.of(2026, 1, 10));
    }

    private List<LieferantenArtikelPreise> staende() {
        em.flush();
        em.clear();
        return em.createQuery("SELECT p FROM LieferantenArtikelPreise p WHERE p.artikel.id = :a ORDER BY p.id",
                LieferantenArtikelPreise.class).setParameter("a", flachstahl.getId()).getResultList();
    }

    private LieferantenArtikelPreise aktuell() {
        return staende().stream().filter(LieferantenArtikelPreise::isAktuell).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Belege vom ältesten zum neuesten: am Ende steht der Preis der neuesten Rechnung")
    void neuesterPreisGewinnt() {
        LieferantDokument neu = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-2", LocalDate.of(2026, 10, 5));
        daten.ware(neu, "4711", "Flachstahl 50x5", "2.50");
        LieferantDokument alt = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDate.of(2026, 8, 20));
        daten.ware(alt, " 4711 ", "Flachstahl 50x5", "2.30");

        nachlauf.laufe();

        LieferantenArtikelPreise stand = aktuell();
        assertThat(stand.getPreis()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(stand.getQuelle()).isEqualTo(PreisQuelle.RECHNUNG);
        assertThat(stand.getNotiz()).isEqualTo("Beleg RE-2");
        assertThat(staende()).extracting(LieferantenArtikelPreise::getPreis)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("2.00"), new BigDecimal("2.30"), new BigDecimal("2.50"));
    }

    @Test
    @DisplayName("Ein zweiter Lauf schreibt keinen weiteren Preisstand")
    void zweiterLaufOhneNeueStaende() {
        LieferantDokument beleg = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-3", LocalDate.of(2026, 9, 1));
        daten.ware(beleg, "4711", "Flachstahl 50x5", "2.40");

        nachlauf.laufe();
        int nachErstemLauf = staende().size();
        nachlauf.laufe();

        assertThat(staende()).hasSize(nachErstemLauf).hasSize(2);
    }

    @Test
    @DisplayName("Angebot zählt als Angebotspreis; Lieferschein und Eingang vor dem 16.08. bleiben außen vor")
    void typUndStichtag() {
        LieferantDokument lieferschein = daten.beleg(lieferant, LieferantDokumentTyp.LIEFERSCHEIN, "LS-1",
                LocalDate.of(2026, 11, 1));
        daten.ware(lieferschein, "4711", "Flachstahl 50x5", "9.99");
        LieferantDokument vorStichtag = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-0",
                LocalDate.of(2026, 11, 2), LocalDateTime.of(2026, 8, 15, 23, 59));
        daten.ware(vorStichtag, "4711", "Flachstahl 50x5", "8.88");
        LieferantDokument angebot = daten.beleg(lieferant, LieferantDokumentTyp.ANGEBOT, "AN-1", LocalDate.of(2026, 9, 3));
        daten.ware(angebot, "4711", "Flachstahl 50x5", "2.20");

        nachlauf.laufe();

        LieferantenArtikelPreise stand = aktuell();
        assertThat(stand.getPreis()).isEqualByComparingTo(new BigDecimal("2.20"));
        assertThat(stand.getQuelle()).isEqualTo(PreisQuelle.ANGEBOT_EMAIL);
    }

    @Test
    @DisplayName("ZUGFeRD/XML: nur mit ausgewiesenem Preis-Typ aus der Datei; geratener Typ wird übersprungen")
    void zugferdNurMitAusgewiesenemTyp() {
        LieferantDokument geraten = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-Z1", LocalDate.of(2026, 10, 1));
        geraten.getGeschaeftsdaten().setDatenquelle("ZUGFERD");
        daten.ware(geraten, "4711", "Flachstahl 50x5", "3.10");
        LieferantDokument ausgewiesen = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-Z2",
                LocalDate.of(2026, 9, 1));
        ausgewiesen.getGeschaeftsdaten().setDatenquelle("XML");
        daten.ware(ausgewiesen, "4711", "Flachstahl 50x5", "2.60");
        em.flush();
        Long ausgewiesenId = ausgewiesen.getId();
        given(ausgewiesenerBelegTyp.lese(argThat(d -> d != null && ausgewiesenId.equals(d.getId()))))
                .willReturn(Optional.of(LieferantDokumentTyp.RECHNUNG));

        nachlauf.laufe();

        LieferantenArtikelPreise stand = aktuell();
        assertThat(stand.getPreis()).isEqualByComparingTo(new BigDecimal("2.60"));
        assertThat(stand.getNotiz()).isEqualTo("Beleg RE-Z2");
    }
}
