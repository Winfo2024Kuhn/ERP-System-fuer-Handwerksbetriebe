package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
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

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FinanzenZugriffInterceptor;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.config.ZeiterfassungSecurityFilter;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenDto;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenEingabe;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenSummeDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.festekosten.FesteKostenService;
import org.example.kalkulationsprogramm.service.festekosten.FesteKostenVorschlaege;
import org.example.kalkulationsprogramm.service.finanzen.FinanzenSichtbarkeitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/**
 * Feste Kosten mit echter Security-Kette und echtem Finanzen-Interceptor: 401 ohne Anmeldung,
 * 403 ohne CSRF und ohne Finanzen-Recht, 400/404 bei ungültigen IDs, Injection-Strings kommen
 * nur als Daten beim Service an. Dummy-Daten.
 */
@WebMvcTest(controllers = FesteKostenController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, FinanzenZugriffInterceptor.class, FesteKostenControllerSecurityTest.FilterBeans.class })
class FesteKostenControllerSecurityTest {

    private static final String EINGABE = "{\"bezeichnung\":\"Werkstattmiete\",\"betrag\":1000,\"rhythmus\":\"MONATLICH\","
            + "\"kostengruppe\":\"RAUM\",\"abMonat\":\"2026-01\",\"bisMonat\":null,\"bwaKontonummer\":\"4210\",\"version\":0}";

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private FrontendUserProfileRepository profiles;
    @MockitoBean private FesteKostenService service;
    @MockitoBean private FesteKostenVorschlaege vorschlaege;
    @MockitoBean private FinanzenSichtbarkeitService finanzen;

    @TestConfiguration
    static class FilterBeans {
        @Bean CloudflareAccessJwtFilter cloudflareAccessJwtFilter() { return new CloudflareAccessJwtFilter(); }
    }

    private static FesteKostenDto dto() {
        return new FesteKostenDto(1L, "Werkstattmiete", new BigDecimal("1000.00"), "MONATLICH", "RAUM",
                "Miete, Strom & Werkstatt", "2026-01", null, "4210", new BigDecimal("1000.00"), 0L);
    }

    @BeforeEach
    void grunddaten() {
        org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest.rechteUnveraendert(users);
        when(finanzen.darfFinanzenSehen(any())).thenReturn(true);
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mvc.perform(get("/api/feste-kosten")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void ohneFinanzenRecht403MitKlartext() throws Exception {
        when(finanzen.darfFinanzenSehen(any())).thenReturn(false);

        mvc.perform(get("/api/feste-kosten")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(
                        "Sie haben keinen Zugriff auf Finanzen & Controlling. Fragen Sie Ihren Administrator."));
        mvc.perform(get("/api/feste-kosten/vorschlaege")).andExpect(status().isForbidden());
        mvc.perform(post("/api/feste-kosten").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(EINGABE))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service, vorschlaege);
    }

    @Test
    @WithMockUser
    void schreibenOhneCsrf403() throws Exception {
        mvc.perform(post("/api/feste-kosten").contentType(MediaType.APPLICATION_JSON).content(EINGABE))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/feste-kosten/1")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void listeStandard50UndSumme() throws Exception {
        when(service.seite(0, 50)).thenReturn(new Seite<>(List.of(dto()), 1, 0, 50));
        when(service.summe()).thenReturn(new FesteKostenSummeDto(new BigDecimal("1000.00")));

        mvc.perform(get("/api/feste-kosten")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eintraege[0].kostengruppeName").value("Miete, Strom & Werkstatt"))
                .andExpect(jsonPath("$.gesamt").value(1));
        mvc.perform(get("/api/feste-kosten/summe")).andExpect(status().isOk())
                .andExpect(jsonPath("$.jeMonatAktuell").value(1000.00));
    }

    @Test
    @WithMockUser
    void anlegen201AendernUndLoeschen204() throws Exception {
        when(service.anlegen(any())).thenReturn(dto());
        when(service.aendern(eq(1L), any())).thenReturn(dto());

        mvc.perform(post("/api/feste-kosten").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(EINGABE))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1));
        mvc.perform(put("/api/feste-kosten/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(EINGABE))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/feste-kosten/1").with(csrf())).andExpect(status().isNoContent());
        verify(service).loeschen(1L);
    }

    @Test
    @WithMockUser
    void ungueltigeIds400UnbekannteId404() throws Exception {
        mvc.perform(delete("/api/feste-kosten/0").with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(put("/api/feste-kosten/-3").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(EINGABE))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/feste-kosten/abc").with(csrf())).andExpect(status().isBadRequest());
        verify(service, never()).loeschen(any());

        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "weg"))
                .when(service).loeschen(Long.MAX_VALUE);
        mvc.perform(delete("/api/feste-kosten/" + Long.MAX_VALUE).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser
    void ungueltigeEingabe400MitMeldung() throws Exception {
        when(service.anlegen(any())).thenThrow(new UngueltigeEingabeException("Der Betrag muss größer als 0 sein."));

        mvc.perform(post("/api/feste-kosten").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(EINGABE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Der Betrag muss größer als 0 sein."));
    }

    @Test
    @WithMockUser
    void injectionStringsKommenNurAlsDatenAn() throws Exception {
        when(service.anlegen(any())).thenReturn(dto());
        String boese = "{\"bezeichnung\":\"x'); DROP TABLE feste_kosten; -- <script>alert(1)</script>\","
                + "\"betrag\":10,\"rhythmus\":\"MONATLICH' OR '1'='1\",\"kostengruppe\":\"RAUM\",\"abMonat\":\"2026-01\"}";

        mvc.perform(post("/api/feste-kosten").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(boese))
                .andExpect(status().isCreated());
        org.mockito.ArgumentCaptor<FesteKostenEingabe> eingabe = org.mockito.ArgumentCaptor.forClass(FesteKostenEingabe.class);
        verify(service).anlegen(eingabe.capture());
        org.assertj.core.api.Assertions.assertThat(eingabe.getValue().bezeichnung()).contains("DROP TABLE");
        mvc.perform(get("/api/feste-kosten").param("seite", "1;DROP").param("groesse", "50"))
                .andExpect(status().isBadRequest());
        verify(service, never()).seite(anyInt(), anyInt());
    }
}
