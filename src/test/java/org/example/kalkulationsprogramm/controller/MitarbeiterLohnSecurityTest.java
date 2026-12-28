package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.MitarbeiterSeiten;
import org.example.kalkulationsprogramm.service.MitarbeiterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Stundenlohn-Verlauf eines Mitarbeiters: Lohndaten, nur mit Lohnrecht ({@code LohnZugriff}: Admin,
 * Geschäftsführung, Abteilung mit „Löhne sehen“). Ändern: {@link MitarbeiterAendernSecurityTest}, Abteilungsfälle:
 * {@link LohnRechtAbteilungSecurityTest}.
 */
@WebMvcTest(MitarbeiterController.class)
@Import({SecurityConfig.class, MitarbeiterLohnSecurityTest.Filters.class})
class MitarbeiterLohnSecurityTest {

    private static final String BODY = "{\"stundenlohn\":18.50,\"gueltigAb\":\"2026-01-01\"}";

    @TestConfiguration
    static class Filters {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private FrontendUserProfileRepository profiles;
    @MockitoBean private MitarbeiterService service;
    @MockitoBean private BelegZugriff belegService;
    @MockitoBean private MitarbeiterSeiten mitarbeiterSeiten;
    @MockitoBean private org.example.kalkulationsprogramm.service.lohn.LohnZugriff lohnZugriff;

    @Test
    @WithMockUser
    void nichtAdminKommtNichtAnDenStundenlohnVerlauf() throws Exception {
        mvc.perform(get("/api/mitarbeiter/1/stundenlohn-historie")).andExpect(status().isForbidden());
        mvc.perform(post("/api/mitarbeiter/1/stundenlohn-historie").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        mvc.perform(put("/api/mitarbeiter/stundenlohn-historie/2").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/mitarbeiter/stundenlohn-historie/2").with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminSiehtDenStundenlohnVerlauf() throws Exception {
        given(lohnZugriff.darfLohnSehen(any())).willReturn(true);
        given(service.listStundenloehne(anyLong())).willReturn(List.of());
        mvc.perform(get("/api/mitarbeiter/1/stundenlohn-historie")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void mitarbeiterListeBleibtFuerAlleAngemeldeten() throws Exception {
        given(service.list()).willReturn(List.of());
        mvc.perform(get("/api/mitarbeiter")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void mitarbeiterSeiteWieDieListeFuerAlleAngemeldeten() throws Exception {
        given(mitarbeiterSeiten.seite(anyInt(), anyInt(), any()))
                .willReturn(new Seite<>(List.of(), 0, 0, 24));
        mvc.perform(get("/api/mitarbeiter/seite")).andExpect(status().isOk());
    }

    @Test
    void mitarbeiterSeiteOhneAnmeldung401() throws Exception {
        mvc.perform(get("/api/mitarbeiter/seite")).andExpect(status().isUnauthorized());
        verifyNoInteractions(mitarbeiterSeiten);
    }
}
