package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.StundensatzEinstellungenRequest;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.UebernahmeErgebnisDto;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.ZusatzkostenRequest;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.VerrechnungslohnService;
import org.example.kalkulationsprogramm.service.verrechnungslohn.StundensatzEinstellungenService;
import org.example.kalkulationsprogramm.service.verrechnungslohn.StundensatzZusatzkostenService;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Stundensatz-Rechner: nur Admins (auch lesend), CSRF, Prüfungen mit verständlichen 400ern. */
@WebMvcTest(VerrechnungslohnController.class)
@Import({SecurityConfig.class, VerrechnungslohnControllerTest.Filters.class})
class VerrechnungslohnControllerTest {

    private static final String SQL = "'; DROP TABLE arbeitsgang; --";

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
    @MockitoBean private VerrechnungslohnService verrechnungslohnService;
    @MockitoBean private StundensatzEinstellungenService einstellungenService;
    @MockitoBean private StundensatzZusatzkostenService zusatzkostenService;

    @BeforeEach
    void setUp() {
        VerrechnungslohnErgebnisDto dto = new VerrechnungslohnErgebnisDto();
        dto.setJahr(2026);
        dto.setModus(VerrechnungslohnErgebnisDto.Modus.HOCHRECHNUNG);
        dto.setSelbstkostenProStunde(new BigDecimal("62.50"));
        dto.setVerkaufspreisProStunde(new BigDecimal("75.00"));
        when(verrechnungslohnService.berechne(anyInt())).thenReturn(dto);
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mvc.perform(get("/api/verrechnungslohn").param("jahr", "2026")).andExpect(status().isUnauthorized());
        verifyNoInteractions(verrechnungslohnService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void nichtAdminBekommt403AuchBeimLesen() throws Exception {
        mvc.perform(get("/api/verrechnungslohn").param("jahr", "2026")).andExpect(status().isForbidden());
        mvc.perform(put("/api/verrechnungslohn/2026/einstellungen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/verrechnungslohn/uebernehmen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"jahr\":2026}")).andExpect(status().isForbidden());
        verifyNoInteractions(verrechnungslohnService, einstellungenService, zusatzkostenService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ohneCsrf403() throws Exception {
        mvc.perform(post("/api/verrechnungslohn/uebernehmen").contentType(MediaType.APPLICATION_JSON)
                .content("{\"jahr\":2026}")).andExpect(status().isForbidden());
        verify(verrechnungslohnService, never()).uebernehmen(anyInt(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void rechnet() throws Exception {
        mvc.perform(get("/api/verrechnungslohn").param("jahr", "2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jahr").value(2026))
                .andExpect(jsonPath("$.modus").value("HOCHRECHNUNG"))
                .andExpect(jsonPath("$.verkaufspreisProStunde").value(75.00))
                .andExpect(jsonPath("$.gemeinkostenQuelle").value("BELEGE"))
                .andExpect(jsonPath("$.einstellungen.gespeichert").value(false))
                .andExpect(jsonPath("$.kostenstellen").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ungueltigesJahr400() throws Exception {
        for (String jahr : List.of("1999", "2101", "-1", SQL)) {
            mvc.perform(get("/api/verrechnungslohn").param("jahr", jahr)).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/verrechnungslohn")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/verrechnungslohn/1999/einstellungen").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        verifyNoInteractions(verrechnungslohnService, einstellungenService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void einstellungenSpeichernUndNeuRechnen() throws Exception {
        mvc.perform(put("/api/verrechnungslohn/2026/einstellungen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interneQuoteProzent\":5,\"gewinnProzent\":20,\"wagnisProzent\":3,"
                                + "\"abteilungAufschlaege\":[{\"abteilungId\":2,\"aufschlagEuro\":4.50}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jahr").value(2026));
        verify(einstellungenService).speichere(eq(2026), eq(new StundensatzEinstellungenRequest(5,
                new BigDecimal("20"), new BigDecimal("3"), List.of(new StundensatzEinstellungenRequest.AbteilungAufschlag(
                2L, new BigDecimal("4.50"))))));

        doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Das Wagnis muss zwischen 0 und 50 % liegen."))
                .when(einstellungenService).speichere(eq(2026), any());
        mvc.perform(put("/api/verrechnungslohn/2026/einstellungen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interneQuoteProzent\":5,\"gewinnProzent\":20,\"wagnisProzent\":80}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Das Wagnis muss zwischen 0 und 50 % liegen."));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void eigenerBetragEinerKostenzeile() throws Exception {
        mvc.perform(put("/api/verrechnungslohn/2026/gemeinkosten/BWA:FAHRZEUG").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"betragJahr\":5100.00}"))
                .andExpect(status().isOk());
        verify(einstellungenService).setzeEigenenBetrag(2026, "BWA:FAHRZEUG", new BigDecimal("5100.00"));

        mvc.perform(put("/api/verrechnungslohn/2026/gemeinkosten/KS:4").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"betragJahr\":null}"))
                .andExpect(status().isOk());
        verify(einstellungenService).setzeEigenenBetrag(eq(2026), eq("KS:4"), isNull());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void zusatzkosten() throws Exception {
        String body = "{\"bezeichnung\":\"<script>alert(1)</script>\",\"betragJahr\":220.32}";
        mvc.perform(post("/api/verrechnungslohn/2026/zusatzkosten").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        verify(zusatzkostenService).anlegen(2026, new ZusatzkostenRequest("<script>alert(1)</script>",
                new BigDecimal("220.32")));

        mvc.perform(put("/api/verrechnungslohn/2026/zusatzkosten/1").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(delete("/api/verrechnungslohn/2026/zusatzkosten/1").with(csrf())).andExpect(status().isOk());
        verify(zusatzkostenService).loeschen(2026, 1L);

        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Zusatzkosten gibt es nicht."))
                .when(zusatzkostenService).loeschen(2026, Long.MAX_VALUE);
        mvc.perform(delete("/api/verrechnungslohn/2026/zusatzkosten/" + Long.MAX_VALUE).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/verrechnungslohn/2026/zusatzkosten/0").with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/verrechnungslohn/2026/zusatzkosten/-1").with(csrf())).andExpect(status().isBadRequest());
        verify(zusatzkostenService, never()).loeschen(anyInt(), eq(0L));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void uebernehmen() throws Exception {
        when(verrechnungslohnService.uebernehmen(2026, false)).thenReturn(new UebernahmeErgebnisDto(14, 2026,
                new BigDecimal("79.13")));

        mvc.perform(post("/api/verrechnungslohn/uebernehmen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jahr\":2026}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aktualisierteArbeitsgaenge").value(14))
                .andExpect(jsonPath("$.jahr").value(2026))
                .andExpect(jsonPath("$.satz").value(79.13));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void uebernehmenNurErhoehungen() throws Exception {
        when(verrechnungslohnService.uebernehmen(2026, true)).thenReturn(new UebernahmeErgebnisDto(3, 2026,
                new BigDecimal("79.13")));

        mvc.perform(post("/api/verrechnungslohn/uebernehmen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jahr\":2026,\"nurErhoehen\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aktualisierteArbeitsgaenge").value(3));
        verify(verrechnungslohnService).uebernehmen(2026, true);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void uebernehmenMitUngueltigemJahrOderOhneStunden() throws Exception {
        for (String body : List.of("{\"jahr\":\"abc\"}", "{kaputt")) {
            mvc.perform(post("/api/verrechnungslohn/uebernehmen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content(body)).andExpect(status().isBadRequest());
        }
        when(verrechnungslohnService.uebernehmen(2026, false)).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Es gibt noch keine verkaufbaren Stunden für 2026. Bitte zuerst Arbeitszeiten hinterlegen."));
        mvc.perform(post("/api/verrechnungslohn/uebernehmen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jahr\":2026}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Es gibt noch keine verkaufbaren Stunden für 2026. Bitte zuerst Arbeitszeiten hinterlegen."));
        verify(verrechnungslohnService, never()).uebernehmen(1999, false);
        // Das Jahr selbst prüft der Service (VerrechnungslohnServiceTest); hier kommt es nur durch.
        when(verrechnungslohnService.uebernehmen(1999, false)).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Bitte ein Jahr zwischen 2000 und 2100 angeben."));
        mvc.perform(post("/api/verrechnungslohn/uebernehmen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jahr\":1999}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte ein Jahr zwischen 2000 und 2100 angeben."));
        verify(zusatzkostenService, never()).loeschen(anyInt(), anyLong());
    }
}
