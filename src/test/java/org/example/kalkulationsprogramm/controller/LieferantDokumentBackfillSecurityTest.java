package org.example.kalkulationsprogramm.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.EmailAttachmentProcessingService;
import org.example.kalkulationsprogramm.service.DokumentAnalyseService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Der Backfill der Lieferanten-Dokumentenketten schreibt über den gesamten
 * Bestand und hat bewusst keinen Button – er darf nur für Admins erreichbar sein.
 */
@WebMvcTest(controllers = LieferantDokumentController.class)
@Import({ SecurityConfig.class, LieferantDokumentBackfillSecurityTest.EchteFilterBeans.class })
class LieferantDokumentBackfillSecurityTest {

    /** Echte Filter-Instanz, siehe ProjektWartungControllerSecurityTest. */
    @org.springframework.boot.test.context.TestConfiguration
    static class EchteFilterBeans {
        @org.springframework.context.annotation.Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DokumentAnalyseService analyseService;
    @MockitoBean
    private LieferantDokumentRepository dokumentRepository;
    @MockitoBean
    private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @MockitoBean
    private LieferantDokumentService dokumentService;
    @MockitoBean
    private EmailRepository emailRepository;
    @MockitoBean
    private EmailAttachmentProcessingService emailAttachmentProcessingService;
    @MockitoBean
    private EmailAttachmentRepository emailAttachmentRepository;
    @MockitoBean
    private DatensatzLockService dokumentLockService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien belegDateien;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService zugriffService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.LieferantDokumentDateiService dokumentDateiService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre freigabeSperre;
    @MockitoBean
    private FrontendUserDetailsService frontendUserDetailsService;

    @ParameterizedTest
    @ValueSource(strings = { "/api/lieferant-dokumente/relink-all", "/api/lieferant-dokumente/lieferant/7/relink" })
    @WithMockUser(roles = "USER")
    @DisplayName("Normaler Benutzer darf den Backfill nicht starten")
    void normalerBenutzerWirdAbgewiesen(String pfad) throws Exception {
        mockMvc.perform(post(pfad).with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(analyseService);
    }

    @ParameterizedTest
    @ValueSource(strings = { "/api/lieferant-dokumente/relink-all", "/api/lieferant-dokumente/lieferant/7/relink" })
    @DisplayName("Ohne Anmeldung kein Zugriff")
    void anonymWirdAbgewiesen(String pfad) throws Exception {
        mockMvc.perform(post(pfad).with(csrf()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(analyseService);
    }

    @org.junit.jupiter.api.Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Admin darf den Backfill für alle Lieferanten starten")
    void adminDarfAlle() throws Exception {
        given(analyseService.relinkAlleDokumente()).willReturn(4);

        mockMvc.perform(post("/api/lieferant-dokumente/relink-all").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.neuVerknuepft").value(4));
    }

    @org.junit.jupiter.api.Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Admin darf den Backfill für einen Lieferanten starten")
    void adminDarfEinenLieferanten() throws Exception {
        given(analyseService.relinkDokumenteByLieferant(7L)).willReturn(2);

        mockMvc.perform(post("/api/lieferant-dokumente/lieferant/7/relink").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.neuVerknuepft").value(2));
    }

    private static RequestPostProcessor csrf() {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf();
    }

    @ParameterizedTest
    @ValueSource(strings = { "/api/lieferant-dokumente/lieferant/7/reanalyze" })
    @WithMockUser(roles = "USER")
    @DisplayName("Massen-Neuanalyse eines Lieferanten ist Admin-Sache")
    void lieferantReanalyseNurAdmin(String pfad) throws Exception {
        mockMvc.perform(post(pfad).with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(analyseService);
    }

    @org.junit.jupiter.api.Test
    @WithMockUser(roles = "USER")
    @DisplayName("Duplikat-Liste (alle Dokumenttypen) ist Admin-Sache")
    void duplikatListeNurAdmin() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/lieferant-dokumente/duplicates"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(geschaeftsdokumentRepository);
    }

    @org.junit.jupiter.api.Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Admin darf die Duplikat-Liste abrufen")
    void adminDarfDuplikatListe() throws Exception {
        given(geschaeftsdokumentRepository.findAllDuplicates()).willReturn(java.util.List.of());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/lieferant-dokumente/duplicates"))
                .andExpect(status().isOk());
    }
}
