package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.service.EmailAbsenderService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Absender-Auskunft unter {@code /api/email} mit echter Security-Filterkette: jeder Angemeldete, sonst niemand. */
@WebMvcTest(controllers = EmailController.class)
@Import({ SecurityConfig.class, EmailControllerSecurityTest.EchteFilterBeans.class })
class EmailControllerSecurityTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private EmailAbsenderService emailAbsenderService;
    @MockitoBean private SystemSettingsService systemSettingsService;

    @ParameterizedTest
    @ValueSource(strings = { "/api/email/from-addresses", "/api/email/dokument-absender" })
    @DisplayName("Ohne Anmeldung 401, die Dienste laufen nicht")
    void ohneAnmeldung(String pfad) throws Exception {
        mockMvc.perform(get(pfad)).andExpect(status().isUnauthorized());
        verifyNoInteractions(emailAbsenderService, systemSettingsService);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = { "/api/email/from-addresses", "/api/email/dokument-absender" })
    @DisplayName("Angemeldet ohne Admin-Rolle: 200")
    void angemeldet(String pfad) throws Exception {
        mockMvc.perform(get(pfad)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    @DisplayName("Ungültige Benutzer-ID gibt 400, der Dienst läuft nicht")
    void ungueltigeId() throws Exception {
        mockMvc.perform(get("/api/email/from-addresses").param("frontendUserId", "1 OR 1=1")).andExpect(status().isBadRequest());
        verifyNoInteractions(emailAbsenderService);
    }
}
