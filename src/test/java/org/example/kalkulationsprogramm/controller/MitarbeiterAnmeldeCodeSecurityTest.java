package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.config.ZeiterfassungSecurityFilter;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.AnmeldeCodeDto;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeQrCode;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeZugriff;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

/**
 * Anmelde-Code-Endpunkte über die echte Filterkette: nur mit Büro-Sitzung, POST nur mit CSRF, und ein
 * Handy-Code im Header öffnet sie nie – auch nicht für den eigenen Mitarbeiter.
 */
@WebMvcTest(controllers = MitarbeiterAnmeldeCodeController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, MitarbeiterAnmeldeCodeSecurityTest.FilterBeans.class })
class MitarbeiterAnmeldeCodeSecurityTest {

    private static final String CODE = "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b";

    @TestConfiguration
    static class FilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired
    MockMvc mvc;
    @MockitoBean
    FrontendUserDetailsService users;
    @MockitoBean
    AnmeldeCodes codes;
    @MockitoBean
    AnmeldeCodeQrCode qrCode;
    @MockitoBean
    AnmeldeCodeZugriff zugriff;

    @BeforeEach
    void maxMustermannHatEinHandy() {
        Mitarbeiter max = new Mitarbeiter();
        max.setId(7L);
        max.setAktiv(true);
        given(codes.findeAktiven(CODE)).willReturn(Optional.of(max));
        given(zugriff.darfSehen(any(), anyLong())).willReturn(true);
        given(codes.zeige(7L)).willReturn(new AnmeldeCodeDto(true, true, CODE));
        given(codes.erneuere(eq(7L), any())).willReturn(new AnmeldeCodeDto(true, true, CODE));
        given(qrCode.png(anyLong(), anyInt(), anyInt())).willReturn(Optional.of(new byte[] { 1 }));
    }

    private void nichtsPassiert() {
        verify(codes, never()).zeige(anyLong());
        verify(codes, never()).erneuere(anyLong(), any());
        verify(qrCode, never()).png(anyLong(), anyInt(), anyInt());
    }

    @Test
    void ohneSitzung401() throws Exception {
        mvc.perform(get("/api/mitarbeiter/7/anmelde-code")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/mitarbeiter/7/anmelde-code").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/mitarbeiter/7/qr-code")).andExpect(status().isUnauthorized());
        nichtsPassiert();
    }

    @Test
    void neuerCodeOhneCsrf403() throws Exception {
        mvc.perform(post("/api/mitarbeiter/7/anmelde-code").with(user("max.mustermann")))
                .andExpect(status().isForbidden());
        verify(codes, never()).erneuere(anyLong(), any());
    }

    @Test
    void mitSitzungUndCsrfGehtEs() throws Exception {
        mvc.perform(get("/api/mitarbeiter/7/anmelde-code").with(user("max.mustermann"))).andExpect(status().isOk());
        mvc.perform(post("/api/mitarbeiter/7/anmelde-code").with(user("max.mustermann")).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/mitarbeiter/7/qr-code").with(user("max.mustermann"))).andExpect(status().isOk());
    }

    /**
     * Gewollte Ausnahme von „Mitarbeiter ändern nur Admins“: Den eigenen Code erneuert jeder selbst („Handy verloren“),
     * deshalb kein {@code @NurAdminAmPc} an diesem Controller. Wer „selbst“ ist, prüft {@code AnmeldeCodeZugriffTest}.
     */
    @Test
    void ohneAdminNurDenEigenenCodeErneuern() throws Exception {
        given(zugriff.darfSehen(any(), eq(8L))).willReturn(false);

        mvc.perform(post("/api/mitarbeiter/7/anmelde-code").with(user("max.mustermann")).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(post("/api/mitarbeiter/8/anmelde-code").with(user("max.mustermann")).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(MitarbeiterAnmeldeCodeController.KEIN_RECHT));

        verify(codes).erneuere(eq(7L), any());
        verify(codes, never()).erneuere(eq(8L), any());
    }

    @Test
    void handyCodeImHeaderOeffnetNichts() throws Exception {
        RequestBuilder[] anfragen = {
                get("/api/mitarbeiter/7/anmelde-code").header("X-Auth-Token", CODE),
                post("/api/mitarbeiter/7/anmelde-code").header("X-Auth-Token", CODE),
                post("/api/mitarbeiter/7/anmelde-code").header("X-Auth-Token", CODE).with(csrf()),
                get("/api/mitarbeiter/7/qr-code").header("X-Auth-Token", CODE),
        };
        for (RequestBuilder anfrage : anfragen) {
            int status = mvc.perform(anfrage).andReturn().getResponse().getStatus();
            assertThat(status).isIn(401, 403);
        }
        nichtsPassiert();
    }
}
