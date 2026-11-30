package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.MinijobGrenzeDto;
import org.example.kalkulationsprogramm.service.EmailAbsenderService;
import org.example.kalkulationsprogramm.service.GewerkService;
import org.example.kalkulationsprogramm.service.KrankenkasseService;
import org.example.kalkulationsprogramm.service.SvSatzService;
import org.example.kalkulationsprogramm.service.lohn.MinijobGrenzeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Minijob-Grenzen unter /api/lohn-stammdaten: lesen darf jeder Angemeldete, ändern (wie alle
 * Lohn-Stammdaten) nur Admins mit CSRF-Token; 400/404 als {message}.
 */
@WebMvcTest(controllers = LohnStammdatenController.class)
@Import({ SecurityConfig.class, LohnStammdatenMinijobGrenzenTest.EchteFilterBeans.class })
class LohnStammdatenMinijobGrenzenTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String URL = "/api/lohn-stammdaten/minijob-grenzen";
    private static final String BODY = "{\"gueltigAb\":\"2028-01-01\",\"betragMonat\":650.00}";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private KrankenkasseService krankenkasseService;
    @MockitoBean private SvSatzService svSatzService;
    @MockitoBean private GewerkService gewerkService;
    @MockitoBean private MinijobGrenzeService minijobGrenzeService;
    @MockitoBean private EmailAbsenderService emailAbsenderService;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;

    private static MinijobGrenzeDto grenze(long id, String ab, String betrag) {
        return new MinijobGrenzeDto(id, LocalDate.parse(ab), new BigDecimal(betrag));
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(minijobGrenzeService);
    }

    @Test
    @WithMockUser
    void listeNeuesteZuerst() throws Exception {
        given(minijobGrenzeService.liste()).willReturn(List.of(grenze(3, "2027-01-01", "633.00"),
                grenze(2, "2026-01-01", "603.00")));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].gueltigAb").value("2027-01-01"))
                .andExpect(jsonPath("$[1].betragMonat").value(603.00))
                .andExpect(jsonPath("$[1].id").value(2));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anlegenOhneCsrf403() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(minijobGrenzeService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anlegen201() throws Exception {
        given(minijobGrenzeService.erstelle(any())).willReturn(grenze(9, "2028-01-01", "650.00"));

        mockMvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.betragMonat").value(650.00));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anlegenMitFehler400AlsMessage() throws Exception {
        given(minijobGrenzeService.erstelle(any()))
                .willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte ein Datum angeben."));

        mockMvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gueltigAb\":null,\"betragMonat\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte ein Datum angeben."));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void textStattDatum400() throws Exception {
        mockMvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gueltigAb\":\"'; DROP TABLE minijob_grenze; --\",\"betragMonat\":\"<script>alert(1)</script>\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(minijobGrenzeService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void aendern200() throws Exception {
        given(minijobGrenzeService.aendere(eq(2L), any())).willReturn(grenze(2, "2028-01-01", "650.00"));

        mockMvc.perform(put(URL + "/2").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gueltigAb").value("2028-01-01"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void aendernUnbekannt404() throws Exception {
        given(minijobGrenzeService.aendere(anyLong(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Minijob-Grenze gibt es nicht."));

        mockMvc.perform(put(URL + "/" + Long.MAX_VALUE).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Diese Minijob-Grenze gibt es nicht."));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ungueltigeId400() throws Exception {
        mockMvc.perform(delete(URL + "/abc").with(csrf())).andExpect(status().isBadRequest());
        verifyNoInteractions(minijobGrenzeService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void loeschen204() throws Exception {
        mockMvc.perform(delete(URL + "/2").with(csrf())).andExpect(status().isNoContent());
        verify(minijobGrenzeService).loesche(2L);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void loeschenOhneCsrf403() throws Exception {
        mockMvc.perform(delete(URL + "/2")).andExpect(status().isForbidden());
        verifyNoInteractions(minijobGrenzeService);
    }

    /** Lohn-Stammdaten ändern nur Admins (Lohndaten); lesen dürfen alle Angemeldeten (Mitarbeiter-Editor). */
    @Test
    @WithMockUser
    void nichtAdminDarfNichtsAendern() throws Exception {
        for (String pfad : List.of("/api/lohn-stammdaten/minijob-grenzen", "/api/lohn-stammdaten/krankenkassen",
                "/api/lohn-stammdaten/sv-saetze", "/api/lohn-stammdaten/gewerke")) {
            mockMvc.perform(post(pfad).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put(pfad + "/2").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete(pfad + "/2").with(csrf())).andExpect(status().isForbidden());
        }
        verifyNoInteractions(minijobGrenzeService, krankenkasseService, svSatzService, gewerkService);
    }
}
