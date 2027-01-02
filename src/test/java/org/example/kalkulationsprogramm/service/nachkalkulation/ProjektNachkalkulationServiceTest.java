package org.example.kalkulationsprogramm.service.nachkalkulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.anteil;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.lagerartikel;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.ArtikelInProjekt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.ArtikelInProjektRepository;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.example.kalkulationsprogramm.repository.KundenabzugRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Lädt Lagerware und Lieferantenanteile gesammelt und verteilt sie auf die Projekte. */
@ExtendWith(MockitoExtension.class)
class ProjektNachkalkulationServiceTest {

    @Mock private ProjektRepository projekte;
    @Mock private ArtikelInProjektRepository artikel;
    @Mock private LieferantDokumentProjektAnteilRepository anteile;
    @Mock private BelegKostenstellenAnteilRepository belegAnteile;

    @Mock private KundenabzugRepository kundenabzuege;

    private ProjektNachkalkulationService service;

    @BeforeEach
    void setUp() {
        service = new ProjektNachkalkulationService(projekte, artikel, anteile, belegAnteile,
                TestSteuer.nettopreise(Steuerart.REGEL), kundenabzuege);
    }

    private static Projekt projekt(Long id, String brutto) {
        Projekt projekt = new Projekt();
        projekt.setId(id);
        projekt.setBruttoPreis(brutto == null ? null : new BigDecimal(brutto));
        return projekt;
    }

    private static ArtikelInProjekt amProjekt(Projekt projekt, ArtikelInProjekt artikel) {
        artikel.setProjekt(projekt);
        return artikel;
    }

    @Test
    @DisplayName("Viele Projekte: je eine Abfrage, jedes Projekt bekommt nur seine Kosten")
    void vieleProjekte() {
        Projekt eins = projekt(1L, "1190.00");
        Projekt zwei = projekt(2L, "2380.00");
        when(artikel.findLagerartikelJeProjekt(List.of(1L, 2L)))
                .thenReturn(List.of(amProjekt(eins, lagerartikel(2, "50.00"))));
        when(anteile.findLieferantenanteileJeProjekt(List.of(1L, 2L)))
                .thenReturn(List.of(anteil(2, 10, 100, null, "300.00"), anteil(1, 11, 50, "0.01", "40.00")));

        Map<Long, ProjektErgebnis> ergebnisse = service
                .fuerProjekte(Arrays.asList(eins, zwei, eins, null, projekt(null, "119.00")));

        assertThat(ergebnisse).containsOnlyKeys(1L, 2L);
        assertThat(ergebnisse.get(1L).ergebnis()).isEqualByComparingTo("880.00");
        assertThat(ergebnisse.get(2L).ergebnis()).isEqualByComparingTo("1700.00");
        verify(artikel, times(1)).findLagerartikelJeProjekt(anyCollection());
        verify(anteile, times(1)).findLieferantenanteileJeProjekt(anyCollection());
    }

    @Test
    @DisplayName("Ohne Projekte läuft keine Abfrage")
    void keineProjekte() {
        assertThat(service.fuerProjekte(List.of())).isEmpty();
        verifyNoInteractions(projekte, artikel, anteile);
    }

    @Test
    @DisplayName("Ein Projekt über die ID; unbekannt bleibt leer")
    void einProjekt() {
        when(projekte.findById(1L)).thenReturn(Optional.of(projekt(1L, "1190.00")));
        when(projekte.findById(9L)).thenReturn(Optional.empty());
        when(artikel.findLagerartikelJeProjekt(List.of(1L))).thenReturn(List.of());
        when(anteile.findLieferantenanteileJeProjekt(List.of(1L))).thenReturn(List.of());

        assertThat(service.fuerProjekt(1L)).get().extracting(ProjektErgebnis::netto)
                .isEqualTo(new BigDecimal("1000.00"));
        assertThat(service.fuerProjekt(9L)).isEmpty();
    }

    @Test
    @DisplayName("Kosten direkt am Beleg zählen dazu, auch wenn Beleg und Dokument dieselbe Nummer tragen")
    void belegkostenZaehlenMit() {
        when(projekte.findById(1L)).thenReturn(Optional.of(projekt(1L, "1190.00")));
        when(artikel.findLagerartikelJeProjekt(List.of(1L))).thenReturn(List.of());
        when(anteile.findLieferantenanteileJeProjekt(List.of(1L)))
                .thenReturn(List.of(anteil(1, 5, 100, null, "300.00")));
        when(belegAnteile.findBeleganteileJeProjekt(List.of(1L))).thenReturn(List.of(
                new org.example.kalkulationsprogramm.repository.LieferantenanteilZeile(1L, null, 50,
                        new BigDecimal("59.50"), new BigDecimal("100.00"), null, 5L)));

        assertThat(service.fuerProjekt(1L)).get().extracting(ProjektErgebnis::ergebnis)
                .isEqualTo(new BigDecimal("650.00"));
    }
}
