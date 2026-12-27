package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Email.EmailBeautifyResponse;
import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenResponse;
import org.example.kalkulationsprogramm.dto.Email.EmailKiAntwortenResponse.Vorschlag;
import org.example.kalkulationsprogramm.service.EmailAiService;
import org.example.kalkulationsprogramm.service.emailki.EmailAntwortService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.emptyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {@code POST /api/email/beautify} und {@code /ki-antworten} mit echter Security-Filterkette. */
@WebMvcTest(controllers = EmailKiController.class)
@Import({ SecurityConfig.class, EmailKiEndpunkteSecurityTest.EchteFilterBeans.class })
class EmailKiEndpunkteSecurityTest {

    private static final String PFAD = "/api/email/ki-antworten";
    private static final String TEXT_PFAD = "/api/email/beautify";
    /** Für beide Adressen gültig, damit nur die Rechte entscheiden. */
    private static final String EINGABE = "{\"body\":\"hallo max\",\"verlauf\":\"Passt das?\"}";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private EmailAiService texte;
    @MockitoBean private EmailAntwortService antworten;

    @ParameterizedTest
    @ValueSource(strings = { PFAD, TEXT_PFAD })
    @DisplayName("Ohne Anmeldung 401, die Dienste laufen nicht")
    void geschuetzt(String pfad) throws Exception {
        mockMvc.perform(post(pfad).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(EINGABE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(antworten, texte);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = { PFAD, TEXT_PFAD })
    @DisplayName("Ohne CSRF-Token 403")
    void ohneCsrf(String pfad) throws Exception {
        mockMvc.perform(post(pfad).contentType(MediaType.APPLICATION_JSON).content(EINGABE)).andExpect(status().isForbidden());
        verifyNoInteractions(antworten, texte);
    }

    @Test
    @WithMockUser
    @DisplayName("Text verbessern: angemeldet ohne Admin-Rolle 200")
    void textVerbessern() throws Exception {
        given(texte.beautify(any(), any(), any(), any())).willReturn(EmailBeautifyResponse.fertig("<p>Hallo Max</p>"));
        mockMvc.perform(post(TEXT_PFAD).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(EINGABE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.body").value("<p>Hallo Max</p>"));
    }

    @Test
    @WithMockUser
    @DisplayName("Angemeldet: Vorschläge als titel und body")
    void vorschlaege() throws Exception {
        given(antworten.schlageVor(any())).willReturn(new EmailKiAntwortenResponse(List.of(new Vorschlag("Zusagen", "<p>Passt.</p>"))));
        mockMvc.perform(post(PFAD).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verlauf\":\"Passt das?\",\"bezug\":{\"kundeId\":1,\"adressen\":[\"max@example.org\"]}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vorschlaege[0].titel").value("Zusagen"))
                .andExpect(jsonPath("$.vorschlaege[0].body").value("<p>Passt.</p>"));
        verify(antworten).schlageVor(argThat(a -> a.bezug().kundeId() == 1L && a.stichworte() == null));
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = { "'; DROP TABLE kunde; --", "<script>alert('XSS')</script>" })
    @DisplayName("SQL- und XSS-Text kommt unverändert beim Dienst an und bricht nichts")
    void boeserText(String text) throws Exception {
        given(antworten.schlageVor(any())).willReturn(new EmailKiAntwortenResponse(List.of()));
        mockMvc.perform(post(PFAD).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(new ObjectMapper().writeValueAsString(Map.of("verlauf", text, "stichworte", text))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.vorschlaege").isEmpty());
        verify(antworten).schlageVor(argThat(a -> a.verlauf().equals(text)));
    }

    @Test
    @WithMockUser
    @DisplayName("400 mit message, 503 wenn ausgeschaltet, 502 ohne Body bei KI-Fehler, 400 bei ungültiger ID")
    void fehler() throws Exception {
        given(antworten.schlageVor(any()))
                .willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Es gibt keine E-Mail, auf die geantwortet wird."))
                .willThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Ausgeschaltet."))
                .willThrow(new IOException("geheimer Mailtext"));
        mockMvc.perform(anfrage("{}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Es gibt keine E-Mail, auf die geantwortet wird."));
        mockMvc.perform(anfrage("{}")).andExpect(status().isServiceUnavailable());
        mockMvc.perform(anfrage("{}")).andExpect(status().isBadGateway()).andExpect(content().string(emptyString()));
        mockMvc.perform(anfrage("{\"verlauf\":\"x\",\"bezug\":{\"kundeId\":\"1 OR 1=1\"}}")).andExpect(status().isBadRequest());
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder anfrage(String json) {
        return post(PFAD).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json);
    }
}
