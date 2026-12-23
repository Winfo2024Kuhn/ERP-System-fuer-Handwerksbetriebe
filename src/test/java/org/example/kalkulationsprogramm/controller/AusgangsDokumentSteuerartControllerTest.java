package org.example.kalkulationsprogramm.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import org.example.kalkulationsprogramm.config.ClientIpConfig;
import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.BauleistungDto;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.steuer.Bauleistung13b;
import org.example.kalkulationsprogramm.service.steuer.SteuerartUmstellungService;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

/** PUT /api/ausgangs-dokumente/{id}/steuerart mit echter Sicherheitskette. */
@WebMvcTest(AusgangsDokumentSteuerartController.class)
@Import({ SecurityConfig.class, ClientIpConfig.class, AusgangsDokumentAnfrageHilfe.class,
        AusgangsDokumentSteuerartControllerTest.EchteFilterBeans.class })
class AusgangsDokumentSteuerartControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String KLEIN = "{\"steuerart\":\"KLEINUNTERNEHMER\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SteuerartUmstellungService umstellung;

    @MockitoBean
    private DatensatzLockService dokumentLockService;

    @MockitoBean
    private FrontendUserDetailsService frontendUserDetailsService;

    @BeforeEach
    void anmeldungBleibtGueltig() {
        SitzungsRechteImTest.rechteUnveraendert(frontendUserDetailsService);
    }

    private static MockHttpServletRequestBuilder anfrage(String id, String body) {
        return put("/api/ausgangs-dokumente/" + id + "/steuerart").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder angemeldet(String id, String body) {
        FrontendUserPrincipal principal = new FrontendUserPrincipal(42L, "max.mustermann", "Max Mustermann", "hash",
                true, Set.of(FrontendUserRole.USER));
        return anfrage(id, body).with(csrf()).with(authentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())));
    }

    @Test
    void stelltUmUndLiefertDasDokument() throws Exception {
        AusgangsGeschaeftsDokumentResponseDto dto = new AusgangsGeschaeftsDokumentResponseDto();
        dto.setId(5L);
        dto.setSteuerart(Steuerart.KLEINUNTERNEHMER);
        given(umstellung.stelleUm(eq(5L), eq("KLEINUNTERNEHMER"), eq(42L), any())).willReturn(dto);

        mockMvc.perform(angemeldet("5", KLEIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steuerart").value("KLEINUNTERNEHMER"));
    }

    @Test
    void bauleistungKommtMitSchalterZurueck() throws Exception {
        AusgangsGeschaeftsDokumentResponseDto dto = new AusgangsGeschaeftsDokumentResponseDto();
        dto.setSteuerart(Steuerart.BAULEISTUNG_13B);
        dto.setBauleistung(new BauleistungDto(true, null));
        given(umstellung.stelleUm(eq(5L), eq("BAULEISTUNG_13B"), eq(42L), any())).willReturn(dto);

        mockMvc.perform(angemeldet("5", "{\"steuerart\":\"BAULEISTUNG_13B\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steuerart").value("BAULEISTUNG_13B"))
                .andExpect(jsonPath("$.bauleistung.aktiv").value(true))
                .andExpect(jsonPath("$.bauleistung.sperrgrund").value(nullValue()));
    }

    @Test
    void sperrgrundUndFehlendeSperreKommenAlsJson() throws Exception {
        given(umstellung.stelleUm(any(), any(), any(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, Bauleistung13b.KEINE_UST_ID_NR))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                        "Dokument wird gerade von einem anderen Benutzer bearbeitet."));

        mockMvc.perform(angemeldet("5", "{\"steuerart\":\"BAULEISTUNG_13B\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein."));
        mockMvc.perform(angemeldet("5", "{\"steuerart\":\"BAULEISTUNG_13B\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Dokument wird gerade von einem anderen Benutzer bearbeitet."));
    }

    @Test
    void ohneAnmeldung401_ohneCsrf403() throws Exception {
        mockMvc.perform(anfrage("5", KLEIN).with(csrf())).andExpect(status().isUnauthorized());
        FrontendUserPrincipal principal = new FrontendUserPrincipal(42L, "max.mustermann", "Max Mustermann", "hash",
                true, Set.of(FrontendUserRole.USER));
        mockMvc.perform(anfrage("5", KLEIN).with(authentication(
                        new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(umstellung);
    }

    @Test
    void meldungenKommenAlsJson() throws Exception {
        given(umstellung.stelleUm(any(), any(), any(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Bitte eine gültige Art der Umsatzsteuer angeben."))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Dokument nicht gefunden."));

        mockMvc.perform(angemeldet("5", "{\"steuerart\":\"'; DROP TABLE x; --\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte eine gültige Art der Umsatzsteuer angeben."));
        mockMvc.perform(angemeldet("999", "{\"steuerart\":\"<script>alert(1)</script>\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Dokument nicht gefunden."));
    }

    @Test
    void ungueltigeId400() throws Exception {
        mockMvc.perform(angemeldet("abc", KLEIN)).andExpect(status().isBadRequest());
        verifyNoInteractions(umstellung);
    }
}
