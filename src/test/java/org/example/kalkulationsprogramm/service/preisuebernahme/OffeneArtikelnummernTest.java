package org.example.kalkulationsprogramm.service.preisuebernahme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelVorschlagDto;
import org.example.kalkulationsprogramm.dto.Lieferant.OffeneArtikelnummerDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;

/** Liste „Neue Artikelnummern“ mit Vorschlag gegen H2. Dummy-Daten. */
@DataJpaTest
@Import({ OffeneArtikelnummern.class, ArtikelVorschlaege.class })
class OffeneArtikelnummernTest {

    private static final Set<LieferantDokumentTyp> ALLE = PreisQuellen.PREIS_TYPEN;

    @Autowired private OffeneArtikelnummern liste;
    @Autowired private EntityManager em;

    private PreisBelegTestdaten daten;
    private Lieferanten lieferant;
    private Artikel flach50;

    @BeforeEach
    void setUp() {
        daten = new PreisBelegTestdaten(em);
        lieferant = daten.lieferant("Muster Stahl KG");
        flach50 = daten.artikel("Flachstahl 50x5 S235JR", Verrechnungseinheit.KILOGRAMM);
        daten.preis(flach50, lieferant, "ALT-50", "2.00", LocalDate.of(2026, 1, 10));
        Artikel flach60 = daten.artikel("Flachstahl 60x5 S235JR", Verrechnungseinheit.KILOGRAMM);
        daten.preis(flach60, lieferant, "ALT-60", "2.10", LocalDate.of(2026, 1, 10));
        // Artikel ohne Preis bei diesem Lieferanten kommt nie als Vorschlag
        daten.artikel("Flachstahl 50x5 S235JR blank", Verrechnungseinheit.KILOGRAMM);

        LieferantDokument re = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDate.of(2026, 10, 1));
        daten.position(re, 1, PositionsArt.WARE, "NEU-50", "Flachstahl 50x5 S235JR", "2.50", "1 kg");
        daten.position(re, 2, PositionsArt.WARE, "NEU-99", "Sechskantschraube M8x40", "0.12", "1 Stk");
        em.flush();
    }

    @Test
    @DisplayName("Seite mit Vorschlag nur bei eindeutigem Treffer")
    void seiteMitVorschlag() {
        Seite<OffeneArtikelnummerDto> seite = liste.seite(lieferant.getId(), ALLE, 0, 25);

        assertThat(seite.gesamt()).isEqualTo(2);
        assertThat(seite.seitenGroesse()).isEqualTo(25);
        OffeneArtikelnummerDto neu50 = seite.eintraege().stream()
                .filter(e -> e.externeArtikelnummer().equals("NEU-50")).findFirst().orElseThrow();
        assertThat(neu50.belegnummer()).isEqualTo("RE-1");
        assertThat(neu50.dokumentId()).isNotNull();
        ArtikelVorschlagDto vorschlag = neu50.vorschlag();
        assertThat(vorschlag.artikelId()).isEqualTo(flach50.getId());
        assertThat(vorschlag.artikelName()).isEqualTo("Flachstahl 50x5 S235JR");
        assertThat(vorschlag.bisherigeArtikelnummer()).isEqualTo("ALT-50");
        assertThat(vorschlag.aktuellerPreis()).isEqualByComparingTo(new BigDecimal("2.00"));
        assertThat(vorschlag.verrechnungseinheit()).isEqualTo("KILOGRAMM");
        assertThat(seite.eintraege()).filteredOn(e -> e.externeArtikelnummer().equals("NEU-99"))
                .singleElement().satisfies(e -> assertThat(e.vorschlag()).isNull());
    }

    @Test
    @DisplayName("groesse=100000 und seite=-1 werden auf 100 bzw. 0 begrenzt; hinter der letzten Seite leer")
    void grenzen() {
        Seite<OffeneArtikelnummerDto> seite = liste.seite(lieferant.getId(), ALLE, -1, 100000);
        assertThat(seite.seite()).isZero();
        assertThat(seite.seitenGroesse()).isEqualTo(100);
        assertThat(seite.eintraege()).hasSize(2);

        Seite<OffeneArtikelnummerDto> zweite = liste.seite(lieferant.getId(), ALLE, 1, 1);
        assertThat(zweite.eintraege()).hasSize(1);
        assertThat(zweite.gesamt()).isEqualTo(2);
        assertThat(zweite.eintraege().get(0).externeArtikelnummer())
                .isNotEqualTo(liste.seite(lieferant.getId(), ALLE, 0, 1).eintraege().get(0).externeArtikelnummer());
        assertThat(liste.seite(lieferant.getId(), ALLE, 5, 25).eintraege()).isEmpty();
    }

    @Test
    @DisplayName("Unbekannter Lieferant → 404")
    void unbekannterLieferant() {
        assertThatThrownBy(() -> liste.seite(Long.MAX_VALUE, ALLE, 0, 25))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Lieferant nicht gefunden.");
    }

    @Test
    @DisplayName("Rechte: nur Nummern aus sichtbaren Belegarten; keine sichtbare Preis-Belegart → leere Seite")
    void nurSichtbareBelegarten() {
        LieferantDokument angebot = daten.beleg(lieferant, LieferantDokumentTyp.ANGEBOT, "AN-1", LocalDate.of(2026, 9, 1));
        daten.position(angebot, 1, PositionsArt.WARE, "NEU-AN", "Rundstahl 20 S235JR", "1.90", "1 kg");
        em.flush();

        Seite<OffeneArtikelnummerDto> nurAngebote = liste.seite(lieferant.getId(), Set.of(LieferantDokumentTyp.ANGEBOT), 0, 25);
        assertThat(nurAngebote.gesamt()).isEqualTo(1);
        assertThat(nurAngebote.eintraege()).extracting(OffeneArtikelnummerDto::externeArtikelnummer)
                .containsExactly("NEU-AN");

        Seite<OffeneArtikelnummerDto> keine = liste.seite(lieferant.getId(), Set.of(), 0, 25);
        assertThat(keine.gesamt()).isZero();
        assertThat(keine.eintraege()).isEmpty();
        assertThat(keine.seitenGroesse()).isEqualTo(25);
    }
}
