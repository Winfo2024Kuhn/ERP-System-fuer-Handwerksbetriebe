package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageNotizBildRepository;
import org.example.kalkulationsprogramm.repository.AnfrageNotizRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.AnfrageLoeschService;
import org.example.kalkulationsprogramm.service.AnfrageService;
import org.example.kalkulationsprogramm.service.AnfrageSuche;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.example.kalkulationsprogramm.service.PdfAiExtractorService;
import org.example.kalkulationsprogramm.service.ZugferdErstellService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** {@code DELETE /api/anfragen/{id}}: Antwortfelder und Statuscodes bleiben gleich. */
class AnfrageControllerLoeschenTest {

    private MockMvc loeschMvc(AnfrageLoeschService loeschService) {
        AnfrageController controller = new AnfrageController(mock(AnfrageService.class),
                mock(AusgangsGeschaeftsDokumentService.class), mock(DateiSpeicherService.class),
                mock(ZugferdErstellService.class), mock(ZugferdExtractorService.class),
                mock(PdfAiExtractorService.class), mock(KundeRepository.class), mock(AnfrageNotizRepository.class),
                mock(AnfrageNotizBildRepository.class), mock(AngemeldeterMitarbeiterService.class),
                mock(DokumentFreigabeService.class), loeschService, mock(AnfrageSuche.class));
        return MockMvcBuilders.standaloneSetup(controller).build();
    }

    /** Antwort des Löschens bleibt gleich: Felder grund, hinweis, kundeMitgeloescht; 200 bei OK. */
    @Test
    void loeschenAntwortetMitGrundHinweisUndKunde() throws Exception {
        AnfrageLoeschService loeschService = mock(AnfrageLoeschService.class);
        when(loeschService.loescheMitPruefung(42L, true)).thenReturn(new AnfrageLoeschService.LoeschResult(
                AnfrageLoeschService.LoeschGrund.OK, true, "Anfrage und verwaister Kunde gelöscht."));

        loeschMvc(loeschService).perform(delete("/api/anfragen/42").param("cascadeKunde", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grund").value("OK"))
                .andExpect(jsonPath("$.hinweis").value("Anfrage und verwaister Kunde gelöscht."))
                .andExpect(jsonPath("$.kundeMitgeloescht").value(true));
    }

    @Test
    void loeschenUnbekannteAnfrageGibt404() throws Exception {
        AnfrageLoeschService loeschService = mock(AnfrageLoeschService.class);
        when(loeschService.loescheMitPruefung(99L, false)).thenReturn(new AnfrageLoeschService.LoeschResult(
                AnfrageLoeschService.LoeschGrund.NICHT_GEFUNDEN, false, "Anfrage existiert nicht (mehr)."));

        loeschMvc(loeschService).perform(delete("/api/anfragen/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.grund").value("NICHT_GEFUNDEN"))
                .andExpect(jsonPath("$.kundeMitgeloescht").value(false));
    }

    @Test
    void loeschenGesperrteAnfrageGibt409MitGrund() throws Exception {
        AnfrageLoeschService loeschService = mock(AnfrageLoeschService.class);
        when(loeschService.loescheMitPruefung(42L, false)).thenReturn(new AnfrageLoeschService.LoeschResult(
                AnfrageLoeschService.LoeschGrund.EMAIL_VORHANDEN, false,
                "An dieser Anfrage hängen bereits E-Mails – nicht löschbar."));

        loeschMvc(loeschService).perform(delete("/api/anfragen/42"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.grund").value("EMAIL_VORHANDEN"))
                .andExpect(jsonPath("$.hinweis").value("An dieser Anfrage hängen bereits E-Mails – nicht löschbar."));
    }

    /**
     * Grenzwerte als ID laufen durch die echte Löschprüfung (Repositories gemockt, nichts gefunden):
     * 404 NICHT_GEFUNDEN, nichts wird gelöscht.
     */
    @ParameterizedTest
    @ValueSource(strings = { "0", "-1", "9223372036854775807" })
    void loeschenMitGrenzwertIdGibt404NichtGefunden(String id) throws Exception {
        var anfrageRepository = mock(AnfrageRepository.class);
        var kalender = mock(AnfrageKalenderBereinigung.class);
        AnfrageLoeschService echteLoeschung = new AnfrageLoeschService(anfrageRepository,
                mock(DateiSpeicherService.class),
                mock(AnfrageDokumentRepository.class),
                mock(KundeRepository.class),
                mock(EmailRepository.class),
                mock(ProjektRepository.class),
                mock(AusgangsGeschaeftsDokumentRepository.class),
                null,
                new TransactionTemplate(
                        mock(PlatformTransactionManager.class)),
                kalender);

        loeschMvc(echteLoeschung).perform(delete("/api/anfragen/" + id).param("cascadeKunde", "true"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.grund").value("NICHT_GEFUNDEN"))
                .andExpect(jsonPath("$.hinweis").value("Anfrage existiert nicht (mehr)."))
                .andExpect(jsonPath("$.kundeMitgeloescht").value(false));
        verify(anfrageRepository).findById(Long.parseLong(id));
        verify(anfrageRepository, never()).delete(any(Anfrage.class));
        verifyNoInteractions(kalender);
    }

    @Test
    void loeschenMitUngueltigerIdGibt400() throws Exception {
        AnfrageLoeschService loeschService = mock(AnfrageLoeschService.class);

        loeschMvc(loeschService).perform(delete("/api/anfragen/abc"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(loeschService);
    }
}
