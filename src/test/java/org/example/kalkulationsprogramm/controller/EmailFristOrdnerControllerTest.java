package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.EmailOrdner;
import org.example.kalkulationsprogramm.dto.Email.UnifiedEmailDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.mail.liste.FristOrdner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Ordner Spam, Newsletter und Papierkorb (nur die letzten 30 Tage): Anmeldung, Parameter, 400 bei
 * ungültigen Werten mit verständlicher Meldung. Pfade und Antwort wie vor Issue #386.
 */
@WebMvcTest(controllers = EmailFristOrdnerController.class)
@Import({ SecurityConfig.class, EmailFristOrdnerControllerTest.EchteFilterBeans.class })
class EmailFristOrdnerControllerTest {

    @org.springframework.boot.test.context.TestConfiguration
    static class EchteFilterBeans {
        @org.springframework.context.annotation.Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private FristOrdner fristOrdner;

    @ParameterizedTest
    @ValueSource(strings = { "spam", "newsletter", "trash" })
    void ohneAnmeldung401(String ordner) throws Exception {
        mockMvc.perform(get("/api/emails/" + ordner)).andExpect(status().isUnauthorized());
        verify(fristOrdner, never()).seite(any(), anyInt(), anyInt(), anyBoolean(), any());
    }

    @ParameterizedTest
    @WithMockUser(username = "max")
    @CsvSource({ "spam, SPAM", "newsletter, NEWSLETTER", "trash, TRASH" })
    void standardwerteWieBisher(String pfad, EmailOrdner ordner) throws Exception {
        UnifiedEmailDto dto = new UnifiedEmailDto();
        dto.setId(42L);
        given(fristOrdner.seite(eq(ordner), eq(0), eq(100), eq(false), any())).willReturn(List.of(dto));

        mockMvc.perform(get("/api/emails/" + pfad))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(42));
    }

    @Test
    @WithMockUser(username = "max")
    void parameterGehenDurch() throws Exception {
        mockMvc.perform(get("/api/emails/spam").param("offset", "200").param("limit", "50")
                .param("nurUngelesen", "true"))
                .andExpect(status().isOk());

        verify(fristOrdner).seite(eq(EmailOrdner.SPAM), eq(200), eq(50), eq(true), any());
    }

    @Test
    @WithMockUser(username = "max")
    void ungueltigeWerte400MitMeldung() throws Exception {
        given(fristOrdner.seite(any(), eq(-1), anyInt(), anyBoolean(), any()))
                .willThrow(new UngueltigeEingabeException("Die Startposition der Liste darf nicht negativ sein."));

        mockMvc.perform(get("/api/emails/trash").param("offset", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Die Startposition der Liste darf nicht negativ sein."));
    }

    @ParameterizedTest
    @WithMockUser(username = "max")
    @CsvSource(delimiter = '|', value = {
            "offset|abc",
            "limit|'; DROP TABLE email; --",
            "nurUngelesen|<script>alert(1)</script>",
            "limit|99999999999999999999" })
    void unlesbareWerte400MitMeldung(String parameter, String wert) throws Exception {
        mockMvc.perform(get("/api/emails/newsletter").param(parameter, wert))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(EmailFristOrdnerController.UNGUELTIGE_ANGABE));
        verify(fristOrdner, never()).seite(any(), anyInt(), anyInt(), anyBoolean(), any());
    }

    @Test
    @WithMockUser(username = "max")
    void schreibenGibtEsHierNicht() throws Exception {
        mockMvc.perform(post("/api/emails/spam").with(csrf())).andExpect(status().isMethodNotAllowed());
    }
}
