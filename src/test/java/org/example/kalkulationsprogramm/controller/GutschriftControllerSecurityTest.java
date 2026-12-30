package org.example.kalkulationsprogramm.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.EnumSet;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftService;
import org.junit.jupiter.api.BeforeEach;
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

/** Rechte, Eingabeprüfung und Fehlermeldungen beim Bestätigen und Ablehnen eines Gutschrift-Vorschlags. */
@WebMvcTest(controllers = GutschriftController.class)
@Import({ SecurityConfig.class, GutschriftControllerSecurityTest.EchteFilterBeans.class })
class GutschriftControllerSecurityTest {

    private static final String JA = "/api/bestellungen-uebersicht/gutschrift-bestaetigen";
    private static final String NEIN = "/api/bestellungen-uebersicht/gutschrift-ablehnen";
    private static final String GUELTIG = "{\"gutschriftId\":2,\"rechnungId\":1,\"stand\":\"abc123\"}";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private LieferantDokumentZugriffService zugriffService;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private FrontendUserProfileRepository frontendUserProfileRepository;
    @MockitoBean private GutschriftService gutschriftService;
    @MockitoBean private LieferantDokumentZuordnungService zuordnungService;

    @BeforeEach
    void allesSichtbar() {
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
        given(zugriffService.istSichtbar(anyLong(), any())).willReturn(true);
    }

    @ParameterizedTest
    @ValueSource(strings = { JA, NEIN })
    void ohneAnmeldung401(String pfad) throws Exception {
        mockMvc.perform(post(pfad).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(gutschriftService);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = { JA, NEIN })
    void ohneDokumentrechte401(String pfad) throws Exception {
        given(zugriffService.sichtbareTypen(any(), any())).willReturn(Optional.empty());

        mockMvc.perform(post(pfad).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(gutschriftService);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = { JA, NEIN })
    void ohneCsrfToken403(String pfad) throws Exception {
        mockMvc.perform(post(pfad).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isForbidden());
        verifyNoInteractions(gutschriftService);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = { JA, NEIN })
    void nichtSichtbareRechnung404(String pfad) throws Exception {
        given(zugriffService.istSichtbar(eq(1L), any())).willReturn(false);

        mockMvc.perform(post(pfad).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(gutschriftService);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = {
            "{}",
            "{\"gutschriftId\":2,\"stand\":\"abc\"}",
            "{\"gutschriftId\":0,\"rechnungId\":1,\"stand\":\"abc\"}",
            "{\"gutschriftId\":2,\"rechnungId\":-1,\"stand\":\"abc\"}",
            "{\"gutschriftId\":\"<script>alert(1)</script>\",\"rechnungId\":1,\"stand\":\"abc\"}" })
    void ungueltigeIds400(String body) throws Exception {
        for (String pfad : new String[] { JA, NEIN }) {
            mockMvc.perform(post(pfad).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(content().string(not(containsString("script"))));
        }
        verifyNoInteractions(gutschriftService);
    }

    @Test
    @WithMockUser
    void standFehltLeerOderZuLang400() throws Exception {
        for (String stand : new String[] { "null", "\"  \"", "\"" + "x".repeat(101) + "\"" }) {
            mockMvc.perform(post(JA).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"gutschriftId\":2,\"rechnungId\":1,\"stand\":" + stand + "}"))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(gutschriftService);
    }

    @Test
    @WithMockUser
    void bestaetigenUndAblehnen() throws Exception {
        given(gutschriftService.bestaetige(any(), any(), any(), any())).willReturn(2);

        mockMvc.perform(post(JA).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.zuordnungen").value(2));
        mockMvc.perform(post(NEIN).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));

        verify(gutschriftService).bestaetige(eq(2L), eq(1L), eq("abc123"), any());
        verify(gutschriftService).lehneAb(eq(2L), eq(1L), any());
    }

    @Test
    @WithMockUser
    void veralteterStand409MitMeldung() throws Exception {
        given(gutschriftService.bestaetige(any(), any(), eq("'; DROP TABLE x; --"), any()))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Lade die Seite neu."));

        mockMvc.perform(post(JA).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gutschriftId\":2,\"rechnungId\":1,\"stand\":\"'; DROP TABLE x; --\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("Lade die Seite neu."));
    }
}
