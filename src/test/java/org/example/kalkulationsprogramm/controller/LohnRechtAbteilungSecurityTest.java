package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.EmailAbsenderService;
import org.example.kalkulationsprogramm.service.GewerkService;
import org.example.kalkulationsprogramm.service.KrankenkasseService;
import org.example.kalkulationsprogramm.service.MitarbeiterSeiten;
import org.example.kalkulationsprogramm.service.MitarbeiterService;
import org.example.kalkulationsprogramm.service.SvSatzService;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.example.kalkulationsprogramm.service.lohn.MinijobGrenzeService;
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

/**
 * Lohnrecht der Abteilung: Den Stundenlohn-Verlauf lesen darf, wen {@link LohnZugriff} durchlässt – also auch eine
 * Abteilung mit „Löhne sehen“, ohne das Recht 403. Ändern dürfen ihn wie die Lohn-Stammdaten unter Firma
 * (Krankenkassen, SV-Sätze, Gewerke, Minijob-Grenzen) nur Admins. Dummy-Daten.
 */
@WebMvcTest(controllers = { MitarbeiterController.class, LohnStammdatenController.class })
@Import({ SecurityConfig.class, LohnRechtAbteilungSecurityTest.Filters.class })
class LohnRechtAbteilungSecurityTest {

    private static final String LOHN = "{\"stundenlohn\":18.50,\"gueltigAb\":\"2026-01-01\"}";
    private static final String GEWERK = "{\"name\":\"Metallbau\",\"bgSatzProzent\":2.1}";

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
    @MockitoBean private MitarbeiterSeiten mitarbeiterSeiten;
    @MockitoBean private KrankenkasseService krankenkasseService;
    @MockitoBean private SvSatzService svSatzService;
    @MockitoBean private GewerkService gewerkService;
    @MockitoBean private MinijobGrenzeService minijobGrenzeService;
    @MockitoBean private EmailAbsenderService emailAbsenderService;
    @MockitoBean private LohnZugriff lohnZugriff;

    @Test
    @WithMockUser
    void mitLohnrechtDerAbteilungStundenlohnVerlaufNurLesen() throws Exception {
        given(lohnZugriff.darfLohnSehen(any())).willReturn(true);
        given(service.listStundenloehne(1L)).willReturn(List.of());

        mvc.perform(get("/api/mitarbeiter/1/stundenlohn-historie")).andExpect(status().isOk());
        for (var anfrage : List.of(
                post("/api/mitarbeiter/1/stundenlohn-historie").contentType(MediaType.APPLICATION_JSON).content(LOHN),
                put("/api/mitarbeiter/stundenlohn-historie/2").contentType(MediaType.APPLICATION_JSON).content(LOHN),
                delete("/api/mitarbeiter/stundenlohn-historie/2"))) {
            mvc.perform(anfrage.with(csrf())).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message")
                            .value("Mitarbeiter ändern nur Admins. Bitte melde dich bei einem Admin."));
        }
        verify(service).listStundenloehne(1L);
        verifyNoMoreInteractions(service);
    }

    @Test
    @WithMockUser
    void ohneLohnrechtStundenlohnVerlauf403() throws Exception {
        given(lohnZugriff.darfLohnSehen(any())).willReturn(false);

        mvc.perform(get("/api/mitarbeiter/1/stundenlohn-historie")).andExpect(status().isForbidden());
        mvc.perform(put("/api/mitarbeiter/stundenlohn-historie/2").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(LOHN)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void lohnStammdatenAendernNurAdminsAuchMitLohnrechtDerAbteilung() throws Exception {
        given(lohnZugriff.darfLohnSehen(any())).willReturn(true);

        mvc.perform(post("/api/lohn-stammdaten/gewerke").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(GEWERK)).andExpect(status().isForbidden());
        mvc.perform(put("/api/lohn-stammdaten/gewerke/3").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(GEWERK)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/lohn-stammdaten/gewerke/3").with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(gewerkService);
        mvc.perform(get("/api/lohn-stammdaten/gewerke")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminAendertLohnStammdaten() throws Exception {
        mvc.perform(delete("/api/lohn-stammdaten/gewerke/3").with(csrf()))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus())
                        .isNotIn(401, 403));
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mvc.perform(get("/api/mitarbeiter/1/stundenlohn-historie")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/lohn-stammdaten/gewerke").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(GEWERK)).andExpect(status().isUnauthorized());
    }
}
