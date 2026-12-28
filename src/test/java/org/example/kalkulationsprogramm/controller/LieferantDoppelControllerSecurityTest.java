package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNotNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelErgebnisDto;
import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelGruppeDto;
import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelVorschauDto;
import org.example.kalkulationsprogramm.service.lieferantduplikat.NummernDoppelBereinigung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** Doppelte Belege ansehen und löschen: nur für Admins, und die Antworten haben die vereinbarte Form. */
@WebMvcTest(controllers = LieferantDoppelController.class)
@Import({ SecurityConfig.class, LieferantDoppelControllerSecurityTest.EchteFilterBeans.class })
class LieferantDoppelControllerSecurityTest {

    private static final String PFAD = "/api/lieferant-dokumente/duplicates";
    private static final NummernDoppelGruppeDto KLAR = new NummernDoppelGruppeDto("RE-4711", "RECHNUNG",
            "Muster GmbH", 2L, List.of(1L), 2, List.of(1L, 2L), false, null);
    private static final NummernDoppelGruppeDto OFFEN = new NummernDoppelGruppeDto("RE-4712", "RECHNUNG",
            "Muster GmbH", null, List.of(), 2, List.of(3L, 4L), true, "Bitte selbst prüfen.");

    /** Echte Filter-Instanz, siehe ProjektWartungControllerSecurityTest. */
    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private NummernDoppelBereinigung bereinigung;
    @MockitoBean
    private FrontendUserDetailsService frontendUserDetailsService;

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Normaler Benutzer: 403 beim Ansehen und Löschen")
    void normalerBenutzer403() throws Exception {
        mockMvc.perform(get(PFAD)).andExpect(status().isForbidden());
        mockMvc.perform(delete(PFAD).with(csrf())).andExpect(status().isForbidden());

        verifyNoInteractions(bereinigung);
    }

    @Test
    @DisplayName("Ohne Anmeldung: 401")
    void ohneAnmeldung401() throws Exception {
        mockMvc.perform(get(PFAD)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(PFAD).with(csrf())).andExpect(status().isUnauthorized());

        verifyNoInteractions(bereinigung);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Löschen ohne CSRF-Token: 403, auch für Admins")
    void ohneCsrf403() throws Exception {
        mockMvc.perform(delete(PFAD)).andExpect(status().isForbidden());

        verifyNoInteractions(bereinigung);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Admin sieht die Vorschau in der vereinbarten Form")
    void vorschau() throws Exception {
        given(bereinigung.vorschau(any()))
                .willReturn(new NummernDoppelVorschauDto("Meldung", 1, 1, List.of(KLAR, OFFEN)));

        mockMvc.perform(get(PFAD)).andExpect(status().isOk()).andExpect(content().json("""
                {"message": "Meldung", "duplikateGesamt": 1, "gruppenVonHandPruefen": 1, "gruppen": [
                 {"dokumentNummer": "RE-4711", "typ": "RECHNUNG", "lieferantName": "Muster GmbH",
                  "behalteId": 2, "loescheIds": [1], "anzahlDuplikate": 2, "dokumentIds": [1, 2],
                  "vonHandPruefen": false, "grund": null},
                 {"dokumentNummer": "RE-4712", "typ": "RECHNUNG", "lieferantName": "Muster GmbH",
                  "behalteId": null, "loescheIds": [], "anzahlDuplikate": 2, "dokumentIds": [3, 4],
                  "vonHandPruefen": true, "grund": "Bitte selbst prüfen."}]}
                """, JsonCompareMode.STRICT));
        verify(bereinigung).vorschau(isNotNull());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Admin löscht, die Antwort hat die vereinbarte Form")
    void loeschen() throws Exception {
        given(bereinigung.loesche(any())).willReturn(new NummernDoppelErgebnisDto("Meldung", 3, 1, 2, List.of(OFFEN)));

        mockMvc.perform(delete(PFAD).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Meldung"))
                .andExpect(jsonPath("$.geloescht").value(3))
                .andExpect(jsonPath("$.uebersprungen").value(1))
                .andExpect(jsonPath("$.gruppenBereinigt").value(2))
                .andExpect(jsonPath("$.vonHandPruefen[0].dokumentIds[1]").value(4));
        verify(bereinigung).loesche(isNotNull());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Lässt sich ein Beleg nicht löschen: 409 mit der Meldung")
    void konflikt409() throws Exception {
        given(bereinigung.loesche(any()))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Dokument 1 lässt sich nicht löschen."));

        mockMvc.perform(delete(PFAD).with(csrf())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Dokument 1 lässt sich nicht löschen."));
    }
}
