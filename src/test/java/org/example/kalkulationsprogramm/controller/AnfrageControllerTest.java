package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageListenFilter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageSeiteResponseDto;
import org.example.kalkulationsprogramm.dto.Produktkategroie.KategorieVorschlagDto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektErstellenDto;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.AnfrageLoeschService;
import org.example.kalkulationsprogramm.service.AnfrageService;
import org.example.kalkulationsprogramm.service.AnfrageSuche;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AnfrageControllerTest {


    @Test
    void projektVorlageUebernimmtKundenEmails() {
        AnfrageService anfrageService = mock(AnfrageService.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        DokumentFreigabeService dokumentFreigabeService = mock(DokumentFreigabeService.class);

        AnfrageController controller = new AnfrageController(anfrageService, ausgangsGeschaeftsDokumentService,
                kundeRepository, dokumentFreigabeService,
                mock(AnfrageLoeschService.class), mock(AnfrageSuche.class));

        Anfrage anfrage = new Anfrage();
        anfrage.setId(42L);
        Kunde kunde = new Kunde();
        kunde.setName("Test Kunde");
        kunde.setKundennummer("KD123");
        anfrage.setKunde(kunde);
        anfrage.setKundenEmails(Arrays.asList("a@example.com", null, "b@example.com", "a@example.com"));

        when(anfrageService.finde(42L)).thenReturn(anfrage);
        when(kundeRepository.findByKundennummerIgnoreCase("KD123")).thenReturn(Optional.of(kunde));

        ResponseEntity<ProjektErstellenDto> response = controller.projektVorlage(42L);
        assertEquals(200, response.getStatusCode().value());
        List<String> emails = response.getBody().getKundenEmails();
        assertEquals(List.of("a@example.com", "b@example.com"), emails);
    }

    @Test
    void produktkategorienVorschlagDelegiertAnService() {
        AnfrageService anfrageService = mock(AnfrageService.class);
        AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService = mock(AusgangsGeschaeftsDokumentService.class);
        KundeRepository kundeRepository = mock(KundeRepository.class);
        DokumentFreigabeService dokumentFreigabeService = mock(DokumentFreigabeService.class);

        AnfrageController controller = new AnfrageController(anfrageService, ausgangsGeschaeftsDokumentService,
                kundeRepository, dokumentFreigabeService,
                mock(AnfrageLoeschService.class), mock(AnfrageSuche.class));

        KategorieVorschlagDto dto = new KategorieVorschlagDto();
        dto.setKategorieId(7L);
        dto.setBezeichnung("Rohbau");
        when(ausgangsGeschaeftsDokumentService.berechneKategorieVorschlagFuerAnfrage(99L))
                .thenReturn(List.of(dto));

        ResponseEntity<List<KategorieVorschlagDto>> response = controller.produktkategorienVorschlag(99L);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
        assertEquals(7L, response.getBody().get(0).getKategorieId());
        verify(ausgangsGeschaeftsDokumentService).berechneKategorieVorschlagFuerAnfrage(99L);
    }

    private AnfrageController neuerController(AnfrageSuche anfrageSuche) {
        return new AnfrageController(mock(AnfrageService.class), mock(AusgangsGeschaeftsDokumentService.class),
                mock(KundeRepository.class), mock(DokumentFreigabeService.class),
                mock(AnfrageLoeschService.class), anfrageSuche);
    }

    private AnfrageController neuerController(AnfrageService anfrageService) {
        return new AnfrageController(anfrageService, mock(AusgangsGeschaeftsDokumentService.class),
                mock(KundeRepository.class), mock(DokumentFreigabeService.class),
                mock(AnfrageLoeschService.class), mock(AnfrageSuche.class));
    }

    @Test
    void beendetHakenSetztNurAbgeschlossen() throws Exception {
        AnfrageService anfrageService = mock(AnfrageService.class);
        AnfrageResponseDto dto = new AnfrageResponseDto();
        dto.setId(42L);
        dto.setAbgeschlossen(true);
        dto.setKurzbeschreibung("Geländer 12 m");
        when(anfrageService.setzeAbgeschlossen(42L, true)).thenReturn(dto);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(neuerController(anfrageService)).build();

        mockMvc.perform(patch("/api/anfragen/42/abgeschlossen").param("abgeschlossen", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.abgeschlossen").value(true))
                .andExpect(jsonPath("$.kurzbeschreibung").value("Geländer 12 m"));

        verify(anfrageService).setzeAbgeschlossen(42L, true);
        verify(anfrageService, never()).aktualisiereAnfrage(anyLong(), any());
    }

    @Test
    void beendetHakenUnbekannteAnfrageGibt404() {
        AnfrageService anfrageService = mock(AnfrageService.class);
        when(anfrageService.setzeAbgeschlossen(99L, false)).thenReturn(null);

        ResponseEntity<AnfrageResponseDto> response = neuerController(anfrageService).setzeAbgeschlossen(99L, false);

        assertEquals(404, response.getStatusCode().value());
    }

    @Test
    void listeOhnePageGibtFlacheListeZurueck() {
        AnfrageSuche anfrageSuche = mock(AnfrageSuche.class);
        AnfrageController controller = neuerController(anfrageSuche);

        AnfrageResponseDto dto = new AnfrageResponseDto();
        dto.setId(1L);
        when(anfrageSuche.suche(null, null, null, null, null, false))
                .thenReturn(List.of(dto));

        List<?> result = controller.liste(null, null, null, null, null, null, false, null);

        assertEquals(1, result.size());
        assertEquals(1L, ((AnfrageResponseDto) result.get(0)).getId());
        verify(anfrageSuche).suche(null, null, null, null, null, false);
        verify(anfrageSuche, never()).sucheSeiteGefiltert(any(), any(), any(), any(), any(), anyBoolean(), any(),
                anyInt(), anyInt());
    }

    @Test
    void listeMitPageRoutetAufPaginierteVariante() {
        AnfrageSuche anfrageSuche = mock(AnfrageSuche.class);
        AnfrageController controller = neuerController(anfrageSuche);

        AnfrageResponseDto dto = new AnfrageResponseDto();
        dto.setId(7L);
        AnfrageSeiteResponseDto seite = new AnfrageSeiteResponseDto(List.of(dto), 25L, 0, 12);
        AnfrageListenFilter ohneFilter = new AnfrageListenFilter(null, null, null, null);
        when(anfrageSuche.sucheSeiteGefiltert(null, null, null, null, null, false, ohneFilter, 0, 12))
                .thenReturn(seite);

        AnfrageSeiteResponseDto result = controller.listeSeite(
                null, null, null, null, null, null, false, null, null, null, null, 0, 12);

        assertEquals(25L, result.gesamt());
        assertEquals(0, result.seite());
        assertEquals(12, result.seitenGroesse());
        assertEquals(1, result.anfragen().size());
        assertEquals(7L, result.anfragen().get(0).getId());
        verify(anfrageSuche).sucheSeiteGefiltert(null, null, null, null, null, false, ohneFilter, 0, 12);
        verify(anfrageSuche, never()).suche(any(), any(), any(), any(), any(), anyBoolean());
    }

    /** Alle Listen-Filter müssen unverändert an den Service durchgereicht werden. */
    @Test
    void listeSeiteReichtAlleFilterDurch() {
        AnfrageSuche anfrageSuche = mock(AnfrageSuche.class);
        AnfrageController controller = neuerController(anfrageSuche);

        AnfrageListenFilter filter = new AnfrageListenFilter("pending", "offen", "webseite", "alt");
        AnfrageSeiteResponseDto seite = new AnfrageSeiteResponseDto(List.of(), 0L, 0, 12);
        when(anfrageSuche.sucheSeiteGefiltert(null, null, null, null, null, false, filter, 0, 12))
                .thenReturn(seite);

        controller.listeSeite(null, null, null, null, null, null, false, "pending", "offen", "webseite", "alt", 0, 12);

        verify(anfrageSuche).sucheSeiteGefiltert(null, null, null, null, null, false, filter, 0, 12);
    }
}
