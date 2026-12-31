package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.dto.Bestellung.BelegZuordnungRequest;
import org.example.kalkulationsprogramm.dto.Bestellung.ProjektAnteil;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.service.beleg.BelegAnteilWunsch;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.beleg.BelegkostenZuordnung;
import org.example.kalkulationsprogramm.service.beleg.DoppelSuche;
import org.example.kalkulationsprogramm.service.beleg.KostenstellenVorschlag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** „Kosten zuordnen“: Rechte, Prüfung der Anteile und was am Beleg gespeichert wird. */
class BelegkostenControllerTest {

    private LieferantDokumentRepository dokumentRepository;
    private KostenstelleRepository kostenstelleRepository;
    private ProjektRepository projektRepository;
    private BelegRepository belegRepository;
    private BelegKostenstellenAnteilRepository belegKostenstellenAnteilRepository;
    private BelegZugriff belegService;
    private BelegkostenController controller;

    @BeforeEach
    void setUp() {
        dokumentRepository = mock(LieferantDokumentRepository.class);
        kostenstelleRepository = mock(KostenstelleRepository.class);
        projektRepository = mock(ProjektRepository.class);
        belegRepository = mock(BelegRepository.class);
        belegKostenstellenAnteilRepository = mock(BelegKostenstellenAnteilRepository.class);
        belegService = mock(BelegZugriff.class);
        BelegkostenZuordnung belegkosten = new BelegkostenZuordnung(belegRepository, belegKostenstellenAnteilRepository,
                new BelegAnteilWunsch(projektRepository, kostenstelleRepository), dokumentRepository,
                mock(DoppelSuche.class), mock(BelegAuditService.class),
                mock(KostenstellenVorschlag.class));
        controller = new BelegkostenController(belegkosten, belegService,
                mock(LieferantDokumentZuordnungService.class));
    }

    @Test
    void offeneBelegeSindOhneBelegBerechtigungGesperrt() {
        when(belegService.aufrufer(isNull(), isNull())).thenReturn(null);

        var response = controller.offene(0, 20, null, null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(belegRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"19", "0.19"})
    void belegdatenLiefernDenMwstSatzAlsAnteilWieDieGeschaeftsdaten(String amBeleg) {
        autorisiereBearbeitung();
        when(belegService.darfSehen(any())).thenReturn(true);
        Beleg beleg = beleg(10L);
        beleg.setMwstSatz(new BigDecimal(amBeleg));
        when(belegRepository.findById(10L)).thenReturn(Optional.of(beleg));

        var response = controller.daten(10L, null, null);

        assertThat(response.getBody().mwstSatz).isEqualByComparingTo("0.19");
    }

    @Test
    void lieferantenDokumentBelegWirdNichtUeberschrieben() {
        autorisiereBearbeitung();
        Beleg beleg = beleg(11L);
        when(belegRepository.findByIdZumAendern(11L)).thenReturn(Optional.of(beleg));
        when(dokumentRepository.findByBelegId(11L)).thenReturn(Optional.of(new LieferantDokument()));

        assertThatThrownBy(() -> controller.ordneZu(requestMitKostenstelle(11L, 99L), null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(belegKostenstellenAnteilRepository, never()).deleteByBelegId(any());
        verify(belegRepository, never()).save(any());
    }

    @Test
    void ungueltigeKostenstelleLoeschtKeineBestehendenSplits() {
        autorisiereBearbeitung();
        Beleg beleg = beleg(12L);
        when(belegRepository.findByIdZumAendern(12L)).thenReturn(Optional.of(beleg));
        when(dokumentRepository.findByBelegId(12L)).thenReturn(Optional.empty());
        when(kostenstelleRepository.findById(99L)).thenReturn(Optional.empty());

        var response = controller.ordneZu(requestMitKostenstelle(12L, 99L), null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(belegKostenstellenAnteilRepository, never()).deleteByBelegId(any());
        verify(belegRepository, never()).save(any());
    }

    @Test
    void projektUndKostenstelleZugleichWirdAbgelehntOhneAlteSplitsZuLoeschen() {
        autorisiereBearbeitung();
        Beleg beleg = beleg(14L);
        when(belegRepository.findByIdZumAendern(14L)).thenReturn(Optional.of(beleg));
        when(dokumentRepository.findByBelegId(14L)).thenReturn(Optional.empty());

        var request = requestMitKostenstelle(14L, 5L);
        request.projektAnteile.get(0).projektId = 77L;
        var response = controller.ordneZu(request, null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(belegKostenstellenAnteilRepository, never()).deleteByBelegId(any());
        verify(belegRepository, never()).save(any());
    }

    @Test
    void unbekanntesProjektLoeschtKeineBestehendenSplits() {
        autorisiereBearbeitung();
        when(belegRepository.findByIdZumAendern(14L)).thenReturn(Optional.of(beleg(14L)));

        var response = controller.ordneZu(requestMitProjekt(14L, 77L), null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("error", "Dieses Projekt gibt es nicht mehr. Wähl es neu aus.");
        verify(belegKostenstellenAnteilRepository, never()).deleteByBelegId(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void projektBekommtEinenAnteilNachBrutto() {
        autorisiereBearbeitung();
        Beleg beleg = beleg(14L);
        Projekt projekt = new Projekt();
        projekt.setId(77L);
        projekt.setBauvorhaben("Balkongeländer Mustermann");
        when(belegRepository.findByIdZumAendern(14L)).thenReturn(Optional.of(beleg));
        when(projektRepository.findById(77L)).thenReturn(Optional.of(projekt));

        var response = controller.ordneZu(requestMitProjekt(14L, 77L), null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(beleg.getKostenstelle()).isNull();
        ArgumentCaptor<List<BelegKostenstellenAnteil>> gespeichert = ArgumentCaptor.forClass(List.class);
        verify(belegKostenstellenAnteilRepository).saveAll(gespeichert.capture());
        assertThat(gespeichert.getValue()).singleElement().satisfies(anteil -> {
            assertThat(anteil.getProjekt()).isSameAs(projekt);
            assertThat(anteil.getKostenstelle()).isNull();
            assertThat(anteil.getBerechneterBetrag()).isEqualByComparingTo("119.00");
        });
    }

    @Test
    void prozentUndBetragGleichzeitigWirdAbgelehntOhneAlteSplitsZuLoeschen() {
        autorisiereBearbeitung();
        Beleg beleg = beleg(15L);
        Kostenstelle kostenstelle = kostenstelle(5L);
        when(belegRepository.findByIdZumAendern(15L)).thenReturn(Optional.of(beleg));
        when(dokumentRepository.findByBelegId(15L)).thenReturn(Optional.empty());
        when(kostenstelleRepository.findById(5L)).thenReturn(Optional.of(kostenstelle));

        var request = requestMitKostenstelle(15L, 5L);
        request.projektAnteile.get(0).betrag = BigDecimal.TEN;
        var response = controller.ordneZu(request, null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(belegKostenstellenAnteilRepository, never()).deleteByBelegId(any());
        verify(belegRepository, never()).save(any());
    }

    @Test
    void absoluterBetragUeberBelegNettoWirdAbgelehntOhneAlteSplitsZuLoeschen() {
        autorisiereBearbeitung();
        Beleg beleg = beleg(16L);
        Kostenstelle kostenstelle = kostenstelle(5L);
        when(belegRepository.findByIdZumAendern(16L)).thenReturn(Optional.of(beleg));
        when(dokumentRepository.findByBelegId(16L)).thenReturn(Optional.empty());
        when(kostenstelleRepository.findById(5L)).thenReturn(Optional.of(kostenstelle));

        var request = requestMitKostenstelle(16L, 5L);
        request.projektAnteile.get(0).prozentanteil = null;
        request.projektAnteile.get(0).betrag = BigDecimal.valueOf(101);
        var response = controller.ordneZu(request, null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(belegKostenstellenAnteilRepository, never()).deleteByBelegId(any());
        verify(belegRepository, never()).save(any());
    }

    @Test
    void vollstaendigeEinzelzuordnungSetztDirekteKostenstelleNachValidierung() {
        autorisiereBearbeitung();
        Beleg beleg = beleg(13L);
        Kostenstelle kostenstelle = kostenstelle(5L);
        when(belegRepository.findByIdZumAendern(13L)).thenReturn(Optional.of(beleg));
        when(dokumentRepository.findByBelegId(13L)).thenReturn(Optional.empty());
        when(kostenstelleRepository.findById(5L)).thenReturn(Optional.of(kostenstelle));

        var response = controller.ordneZu(requestMitKostenstelle(13L, 5L), null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(beleg.getKostenstelle()).isSameAs(kostenstelle);
        verify(belegKostenstellenAnteilRepository).deleteByBelegId(13L);
        verify(belegRepository).save(beleg);
    }

    @Test
    void kassenUmbuchungKannNichtKostenstelleZugeordnetWerden() {
        autorisiereBearbeitung();
        Beleg beleg = beleg(17L);
        beleg.setIstUmbuchung(true);
        when(belegRepository.findByIdZumAendern(17L)).thenReturn(Optional.of(beleg));

        var response = controller.ordneZu(requestMitKostenstelle(17L, 5L), null, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(dokumentRepository, kostenstelleRepository, belegKostenstellenAnteilRepository);
        verify(belegRepository, never()).save(any());
    }

    private void autorisiereBearbeitung() {
        Mitarbeiter caller = new Mitarbeiter();
        when(belegService.aufrufer(isNull(), isNull())).thenReturn(caller);
        when(belegService.darfScannen(caller)).thenReturn(true);
    }

    private Beleg beleg(Long id) {
        Beleg beleg = new Beleg();
        beleg.setId(id);
        beleg.setBelegDatum(LocalDate.of(2026, 5, 24));
        beleg.setBetragNetto(BigDecimal.valueOf(100));
        beleg.setBetragBrutto(BigDecimal.valueOf(119));
        return beleg;
    }

    private Kostenstelle kostenstelle(Long id) {
        Kostenstelle kostenstelle = new Kostenstelle();
        kostenstelle.setId(id);
        kostenstelle.setBezeichnung("Werkstatt");
        return kostenstelle;
    }

    private BelegZuordnungRequest requestMitProjekt(Long belegId, Long projektId) {
        BelegZuordnungRequest request = requestMitKostenstelle(belegId, null);
        request.projektAnteile.get(0).projektId = projektId;
        return request;
    }

    private BelegZuordnungRequest requestMitKostenstelle(Long belegId, Long kostenstelleId) {
        ProjektAnteil anteil = new ProjektAnteil();
        anteil.kostenstelleId = kostenstelleId;
        anteil.prozentanteil = BigDecimal.valueOf(100);

        BelegZuordnungRequest request =
                new BelegZuordnungRequest();
        request.belegId = belegId;
        request.projektAnteile = List.of(anteil);
        return request;
    }
}
