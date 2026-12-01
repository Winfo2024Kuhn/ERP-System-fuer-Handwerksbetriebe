package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.kalkulationsprogramm.config.ClientIpConfig;
import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.AutoMahnVersandService;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.example.kalkulationsprogramm.service.FreigabeAbloesungService;
import org.example.kalkulationsprogramm.service.dokumentstand.DokumentStandService;
import org.example.kalkulationsprogramm.service.dokumentstand.WiederherstellungsZaehlerPruefung;
import org.example.kalkulationsprogramm.service.stornoneuauflage.StornoNeuauflageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * „Neue Rechnung aus Storno“ läuft mit den echten Filterketten: ohne Anmeldung 401, ohne CSRF-Token
 * 403, angemeldet mit Token 200 – wie die Nachbar-Endpunkte (Storno, Anlegen) für jeden Benutzer.
 */
@WebMvcTest(controllers = AusgangsGeschaeftsDokumentController.class)
@Import({ SecurityConfig.class, ClientIpConfig.class, NeuAusStornoSecurityTest.EchteFilterBeans.class })
class NeuAusStornoSecurityTest {

    @org.springframework.boot.test.context.TestConfiguration
    static class EchteFilterBeans {
        @org.springframework.context.annotation.Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String PFAD = "/api/ausgangs-dokumente/14/neu-aus-storno";

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private MitarbeiterRepository mitarbeiterRepository;
    @MockitoBean private AusgangsGeschaeftsDokumentService service;
    @MockitoBean private DokumentFreigabeService dokumentFreigabeService;
    @MockitoBean private FreigabeAbloesungService freigabeAbloesungService;
    @MockitoBean private AusgangsGeschaeftsDokumentAuditService auditService;
    @MockitoBean private AutoMahnVersandService autoMahnVersandService;
    @MockitoBean private DatensatzLockService dokumentLockService;
    @MockitoBean private DokumentStandService standService;
    @MockitoBean private WiederherstellungsZaehlerPruefung zaehlerPruefung;
    @MockitoBean private StornoNeuauflageService stornoNeuauflageService;

    @Test
    @DisplayName("Ohne Anmeldung: 401")
    void ohneAnmeldung() throws Exception {
        mockMvc.perform(post(PFAD).with(csrf())).andExpect(status().isUnauthorized());
        verifyNoInteractions(stornoNeuauflageService);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Ohne CSRF-Token: 403")
    void ohneCsrf() throws Exception {
        mockMvc.perform(post(PFAD)).andExpect(status().isForbidden());
        verifyNoInteractions(stornoNeuauflageService);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Angemeldeter Benutzer (kein Admin) mit CSRF-Token: 200")
    void angemeldet() throws Exception {
        AusgangsGeschaeftsDokument neu = new AusgangsGeschaeftsDokument();
        neu.setId(20L);
        given(stornoNeuauflageService.neuAusStorno(eq(14L), any(), any())).willReturn(neu);
        given(service.findById(20L)).willReturn(
                new org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto());

        mockMvc.perform(post(PFAD).with(csrf())).andExpect(status().isOk());
    }
}
