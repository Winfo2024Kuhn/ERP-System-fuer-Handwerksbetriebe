package org.example.kalkulationsprogramm.service.preisuebernahme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.LieferantenArtikelPreise;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerIgnorierenRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerZuordnenRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.ArtikelnummerZuordnungErgebnisDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LieferantArtikelnummerIgnoriertRepository;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;

/**
 * Neue Artikelnummer einem Artikel zuordnen bzw. ausblenden – gegen H2 mit der echten Preisübernahme.
 * Dummy-Daten.
 */
@DataJpaTest
@Import({ ArtikelnummerZuordnung.class, BelegPreisUebernahme.class, PreisUebernahmeService.class })
class ArtikelnummerZuordnungTest {

    /** Wer alle Preis-Belegarten sehen darf. */
    private static final Set<LieferantDokumentTyp> ALLE = PreisQuellen.PREIS_TYPEN;

    @MockitoBean private AusgewiesenerBelegTyp ausgewiesenerBelegTyp;

    @Autowired private ArtikelnummerZuordnung zuordnung;
    @Autowired private LieferantArtikelnummerIgnoriertRepository offene;
    @Autowired private EntityManager em;

    private PreisBelegTestdaten daten;
    private Lieferanten lieferant;
    private Artikel flachstahl;

    @BeforeEach
    void setUp() {
        daten = new PreisBelegTestdaten(em);
        lieferant = daten.lieferant("Muster Stahl KG");
        flachstahl = daten.artikel("Flachstahl 50x5", Verrechnungseinheit.KILOGRAMM);
    }

    private ArtikelnummerZuordnungErgebnisDto ordneZu(String nummer, Long artikelId) {
        ArtikelnummerZuordnungErgebnisDto ergebnis = zuordnung.zuordnen(lieferant.getId(), ALLE,
                new ArtikelnummerZuordnenRequest(nummer, artikelId));
        em.flush();
        em.clear();
        return ergebnis;
    }

    private List<LieferantenArtikelPreise> staende() {
        return em.createQuery("SELECT p FROM LieferantenArtikelPreise p WHERE p.artikel.id = :a ORDER BY p.id",
                LieferantenArtikelPreise.class).setParameter("a", flachstahl.getId()).getResultList();
    }

    private LieferantenArtikelPreise aktuell() {
        return staende().stream().filter(LieferantenArtikelPreise::isAktuell).findFirst().orElseThrow();
    }

    private void rechnung(String nummer, LocalDate datum, String artikelnummer, String preis, String preiseinheit) {
        LieferantDokument beleg = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, nummer, datum);
        daten.position(beleg, 1, PositionsArt.WARE, artikelnummer, "Flachstahl 50x5", preis, preiseinheit);
    }

    @Test
    @DisplayName("Artikel hat schon eine Preiszeile: Nummer wird umgestellt, neuester Belegpreis gewinnt")
    void bestehendeZeileBekommtNeueNummerUndNeuestenPreis() {
        daten.preis(flachstahl, lieferant, "ALT-1", "2.00", LocalDate.of(2026, 1, 10));
        rechnung("RE-2", LocalDate.of(2026, 10, 1), "NEU-1", "2.50", "1 kg");
        rechnung("RE-1", LocalDate.of(2026, 9, 1), "neu-1", "2.30", "1 kg");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = ordneZu(" NEU-1 ", flachstahl.getId());

        assertThat(ergebnis.zugeordnet()).isTrue();
        assertThat(ergebnis.preisUebernommen()).isTrue();
        assertThat(ergebnis.neuerPreis()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(ergebnis.hinweis()).isNull();
        LieferantenArtikelPreise stand = aktuell();
        assertThat(stand.getExterneArtikelnummer()).isEqualTo("NEU-1");
        assertThat(stand.getQuelle()).isEqualTo(PreisQuelle.RECHNUNG);
        assertThat(stand.getNotiz()).isEqualTo("Beleg RE-2");
        assertThat(staende()).extracting(LieferantenArtikelPreise::getNotiz)
                .contains("Artikelnummer geändert, vorher ALT-1");
        assertThat(staende()).extracting(LieferantenArtikelPreise::getExterneArtikelnummer).contains("ALT-1");
        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NEU-1")).isFalse();
    }

    @Test
    @DisplayName("Artikel ohne Preiszeile bei diesem Lieferanten: neue Zeile mit dem Preis des neuesten Belegs")
    void ohneZeileWirdAngelegt() {
        rechnung("RE-1", LocalDate.of(2026, 9, 1), "NEU-2", "2.30", "1 kg");
        LieferantDokument angebot = daten.beleg(lieferant, LieferantDokumentTyp.ANGEBOT, "AN-1", LocalDate.of(2026, 10, 2));
        daten.position(angebot, 1, PositionsArt.WARE, "NEU-2", "Flachstahl 50x5", "240.00", "100 kg");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = ordneZu("NEU-2", flachstahl.getId());

        assertThat(ergebnis.zugeordnet()).isTrue();
        assertThat(ergebnis.preisUebernommen()).isTrue();
        assertThat(ergebnis.neuerPreis()).isEqualByComparingTo(new BigDecimal("2.40"));
        LieferantenArtikelPreise stand = aktuell();
        assertThat(staende()).hasSize(1);
        assertThat(stand.getExterneArtikelnummer()).isEqualTo("NEU-2");
        assertThat(stand.getQuelle()).isEqualTo(PreisQuelle.ANGEBOT_EMAIL);
        assertThat(stand.getNotiz()).isEqualTo("Beleg AN-1");
        assertThat(stand.getPreisAenderungsdatum().getTime())
                .isEqualTo(PreisBelegTestdaten.datum(LocalDate.of(2026, 10, 2)).getTime());
    }

    @Test
    @DisplayName("Einheitenwiderspruch mit Preiszeile: Nummer wird gemerkt, Preis bleibt, Antwort sagt warum")
    void einheitenWiderspruchMitZeile() {
        daten.preis(flachstahl, lieferant, "ALT-1", "2.00", LocalDate.of(2026, 1, 10));
        rechnung("RE-1", LocalDate.of(2026, 10, 1), "NEU-3", "12.00", "1 C62");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = ordneZu("NEU-3", flachstahl.getId());

        assertThat(ergebnis.zugeordnet()).isTrue();
        assertThat(ergebnis.preisUebernommen()).isFalse();
        assertThat(ergebnis.neuerPreis()).isNull();
        assertThat(ergebnis.hinweis()).isEqualTo(
                "Die Rechnung nennt einen Stückpreis, der Artikel wird in Kilogramm geführt. Der Preis bleibt unverändert.");
        assertThat(aktuell().getExterneArtikelnummer()).isEqualTo("NEU-3");
        assertThat(aktuell().getPreis()).isEqualByComparingTo(new BigDecimal("2.00"));
    }

    @Test
    @DisplayName("Einheitenwiderspruch ohne Preiszeile: nichts wird angelegt, die Nummer bleibt offen")
    void einheitenWiderspruchOhneZeile() {
        rechnung("RE-1", LocalDate.of(2026, 10, 1), "NEU-4", "12.00", "1 Stk");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = ordneZu("NEU-4", flachstahl.getId());

        assertThat(ergebnis.zugeordnet()).isFalse();
        assertThat(ergebnis.preisUebernommen()).isFalse();
        assertThat(ergebnis.hinweis()).isEqualTo("Die Rechnung nennt einen Stückpreis, der Artikel wird in "
                + "Kilogramm geführt. Die Nummer wurde nicht zugeordnet, bitte einen passenden Artikel wählen.");
        assertThat(staende()).isEmpty();
        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NEU-4")).isTrue();
    }

    @Test
    @DisplayName("Gespeicherter Preis neuer als alle Belege: Nummer wird gemerkt, Preis bleibt")
    void gespeicherterPreisIstNeuer() {
        daten.preis(flachstahl, lieferant, "ALT-1", "2.00", LocalDate.of(2026, 12, 1));
        rechnung("RE-1", LocalDate.of(2026, 10, 1), "NEU-5", "2.50", "1 kg");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = ordneZu("NEU-5", flachstahl.getId());

        assertThat(ergebnis.zugeordnet()).isTrue();
        assertThat(ergebnis.preisUebernommen()).isFalse();
        assertThat(ergebnis.hinweis()).isEqualTo("Der gespeicherte Preis ist neuer als die Belege und bleibt unverändert.");
        assertThat(aktuell().getExterneArtikelnummer()).isEqualTo("NEU-5");
        assertThat(aktuell().getPreis()).isEqualByComparingTo(new BigDecimal("2.00"));
    }

    @Test
    @DisplayName("Gleicher Preis wie im neuesten Beleg: Nummer wird gemerkt, kein weiterer Preisstand")
    void gleicherPreis() {
        daten.preis(flachstahl, lieferant, "ALT-1", "2.50", LocalDate.of(2026, 1, 10));
        rechnung("RE-1", LocalDate.of(2026, 10, 1), "NEU-6", "2.50", "1 kg");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = ordneZu("NEU-6", flachstahl.getId());

        assertThat(ergebnis.zugeordnet()).isTrue();
        assertThat(ergebnis.preisUebernommen()).isFalse();
        assertThat(ergebnis.hinweis()).isEqualTo("Der Preis aus dem neuesten Beleg ist schon eingetragen.");
        assertThat(staende()).hasSize(2);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "   " })
    @DisplayName("Leere Nummer → 400 „Bitte eine Artikelnummer angeben.“")
    void leereNummer(String nummer) {
        assertThatThrownBy(() -> zuordnung.zuordnen(lieferant.getId(), ALLE,
                new ArtikelnummerZuordnenRequest(nummer, flachstahl.getId())))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte eine Artikelnummer angeben.");
        assertThatThrownBy(() -> zuordnung.ignorieren(lieferant.getId(), ALLE, new ArtikelnummerIgnorierenRequest(nummer)))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte eine Artikelnummer angeben.");
    }

    @Test
    @DisplayName("Überlange Nummer (65 Zeichen) → 400")
    void ueberlangeNummer() {
        assertThatThrownBy(() -> zuordnung.zuordnen(lieferant.getId(), ALLE,
                new ArtikelnummerZuordnenRequest("A".repeat(65), flachstahl.getId())))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Bitte eine Artikelnummer angeben.");
    }

    @Test
    @DisplayName("Unbekannter Artikel → 400, nicht offene Nummer (auch SQL-Text) → 400, unbekannter Lieferant → 404")
    void fehlerfaelle() {
        rechnung("RE-1", LocalDate.of(2026, 10, 1), "NEU-7", "2.50", "1 kg");
        em.flush();

        for (Long artikelId : new Long[] { null, 0L, -1L, Long.MAX_VALUE }) {
            assertThatThrownBy(() -> zuordnung.zuordnen(lieferant.getId(), ALLE,
                    new ArtikelnummerZuordnenRequest("NEU-7", artikelId)))
                    .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Artikel nicht gefunden.");
        }
        assertThatThrownBy(() -> zuordnung.zuordnen(lieferant.getId(), ALLE,
                new ArtikelnummerZuordnenRequest("'; DROP TABLE lieferanten; --", flachstahl.getId())))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Diese Artikelnummer ist nicht offen.");
        assertThatThrownBy(() -> zuordnung.zuordnen(Long.MAX_VALUE, ALLE,
                new ArtikelnummerZuordnenRequest("NEU-7", flachstahl.getId())))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Lieferant nicht gefunden.");
        assertThatThrownBy(() -> zuordnung.ignorieren(Long.MAX_VALUE, ALLE, new ArtikelnummerIgnorierenRequest("NEU-7")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Lieferant nicht gefunden.");
    }

    @Test
    @DisplayName("Ignorieren blendet die Nummer aus, zweimal ist kein Fehler")
    void ignorieren() {
        rechnung("RE-1", LocalDate.of(2026, 10, 1), "NEU-8", "2.50", "1 kg");
        em.flush();

        zuordnung.ignorieren(lieferant.getId(), ALLE, new ArtikelnummerIgnorierenRequest(" neu-8 "));
        zuordnung.ignorieren(lieferant.getId(), ALLE, new ArtikelnummerIgnorierenRequest("NEU-8"));
        em.flush();

        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NEU-8")).isFalse();
    }

    @Test
    @DisplayName("Kein Beleg mit Datum, ohne Preiszeile: nichts gespeichert, zugeordnet=false")
    void keinBelegMitDatum() {
        LieferantDokument ohneDatum = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-9", null);
        daten.position(ohneDatum, 1, PositionsArt.WARE, "NEU-9", "Flachstahl 50x5", "2.50", "1 kg");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = ordneZu("NEU-9", flachstahl.getId());

        assertThat(ergebnis.zugeordnet()).isFalse();
        assertThat(ergebnis.preisUebernommen()).isFalse();
        assertThat(ergebnis.hinweis()).isEqualTo(ZuordnungsHinweise.KEIN_BELEG);
        assertThat(staende()).isEmpty();
        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NEU-9")).isTrue();
    }

    @Test
    @DisplayName("Preis rundet auf 0, ohne Preiszeile: nichts gespeichert, zugeordnet=false")
    void preisNull() {
        rechnung("RE-10", LocalDate.of(2026, 10, 1), "NEU-10", "0.01", "1000 kg");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = ordneZu("NEU-10", flachstahl.getId());

        assertThat(ergebnis.zugeordnet()).isFalse();
        assertThat(ergebnis.preisUebernommen()).isFalse();
        assertThat(ergebnis.hinweis()).isNotBlank();
        assertThat(staende()).isEmpty();
    }

    @Test
    @DisplayName("Rechte: Nummer nur aus nicht sichtbaren Belegarten → „nicht offen“, auch beim Ignorieren")
    void nichtSichtbareBelegarten() {
        rechnung("RE-11", LocalDate.of(2026, 10, 1), "NEU-11", "2.50", "1 kg");
        em.flush();

        for (Set<LieferantDokumentTyp> sichtbar : List.of(Set.of(LieferantDokumentTyp.ANGEBOT),
                Set.<LieferantDokumentTyp>of())) {
            assertThatThrownBy(() -> zuordnung.zuordnen(lieferant.getId(), sichtbar,
                    new ArtikelnummerZuordnenRequest("NEU-11", flachstahl.getId())))
                    .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Diese Artikelnummer ist nicht offen.");
        }
        for (Set<LieferantDokumentTyp> sichtbar : List.of(Set.of(LieferantDokumentTyp.ANGEBOT),
                Set.<LieferantDokumentTyp>of())) {
            assertThatThrownBy(() -> zuordnung.ignorieren(lieferant.getId(), sichtbar,
                    new ArtikelnummerIgnorierenRequest("NEU-11")))
                    .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Diese Artikelnummer ist nicht offen.");
        }
        assertThat(offene.istOffen(lieferant.getId(), ALLE, "NEU-11")).isTrue();
        assertThat(staende()).isEmpty();
    }

    @Test
    @DisplayName("Rechte: Preis nur aus sichtbaren Belegarten (neuere Rechnung unsichtbar → Angebotspreis)")
    void preisNurAusSichtbarenBelegen() {
        LieferantDokument angebot = daten.beleg(lieferant, LieferantDokumentTyp.ANGEBOT, "AN-12", LocalDate.of(2026, 9, 1));
        daten.position(angebot, 1, PositionsArt.WARE, "NEU-12", "Flachstahl 50x5", "2.20", "1 kg");
        rechnung("RE-12", LocalDate.of(2026, 10, 1), "NEU-12", "2.90", "1 kg");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = zuordnung.zuordnen(lieferant.getId(),
                Set.of(LieferantDokumentTyp.ANGEBOT), new ArtikelnummerZuordnenRequest("NEU-12", flachstahl.getId()));

        assertThat(ergebnis.neuerPreis()).isEqualByComparingTo(new BigDecimal("2.20"));
    }

    @Test
    @DisplayName("ZUGFeRD-Beleg mit nur geratenem Typ liefert beim Zuordnen keinen Preis")
    void zugferdMitGeratenemTyp() {
        LieferantDokument beleg = daten.beleg(lieferant, LieferantDokumentTyp.RECHNUNG, "RE-13", LocalDate.of(2026, 10, 1));
        beleg.getGeschaeftsdaten().setDatenquelle("ZUGFERD");
        daten.position(beleg, 1, PositionsArt.WARE, "NEU-13", "Flachstahl 50x5", "2.50", "1 kg");
        em.flush();

        ArtikelnummerZuordnungErgebnisDto ergebnis = ordneZu("NEU-13", flachstahl.getId());

        assertThat(ergebnis.zugeordnet()).isFalse();
        assertThat(ergebnis.hinweis()).isEqualTo(ZuordnungsHinweise.KEIN_BELEG);
        assertThat(staende()).isEmpty();
    }
}
