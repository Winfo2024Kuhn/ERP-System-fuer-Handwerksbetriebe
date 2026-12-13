package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Email.SpamAuswertungDto;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.einordnung.SpamAuswertungService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Spam-Auswertung: nur Admins, nur Zahlen, Zeitraum 1–365 Tage. */
@WebMvcTest(SpamAuswertungController.class)
@Import({ SecurityConfig.class, SpamAuswertungControllerTest.Filters.class })
class SpamAuswertungControllerTest {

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
    @MockitoBean private SpamAuswertungService service;

    @BeforeEach
    void setUp() {
        when(service.auswerten(anyInt())).thenAnswer(aufruf -> {
            int tage = aufruf.getArgument(0);
            if (tage < 1 || tage > 365) {
                throw new IllegalArgumentException("Bitte einen Zeitraum zwischen 1 und 365 Tagen wählen.");
            }
            return new SpamAuswertungDto(tage, 4, 2, 57, 11, 3);
        });
    }

    @Test
    void ohneAnmeldungAbgewiesen() throws Exception {
        mvc.perform(get("/api/emails/spam-auswertung")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "USER")
    void ohneAdminrechtVerboten() throws Exception {
        mvc.perform(get("/api/emails/spam-auswertung")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void standardSind30Tage() throws Exception {
        mvc.perform(get("/api/emails/spam-auswertung"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tage").value(30))
                .andExpect(jsonPath("$.istSpamVonHand").value(4))
                .andExpect(jsonPath("$.keinSpamVonHand").value(2))
                .andExpect(jsonPath("$.automatischSpam").value(57))
                .andExpect(jsonPath("$.kiPruefungen").value(11))
                .andExpect(jsonPath("$.vielleichtSpamOffen").value(3));
        verify(service).auswerten(30);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ungueltigerZeitraumGibt400() throws Exception {
        for (String tage : new String[] { "0", "366", "-5" }) {
            mvc.perform(get("/api/emails/spam-auswertung").param("tage", tage))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte einen Zeitraum zwischen 1 und 365 Tagen wählen."));
        }
        for (String tage : new String[] { "abc", "' OR 1=1 --", "<script>alert(1)</script>", "99999999999" }) {
            mvc.perform(get("/api/emails/spam-auswertung").param("tage", tage))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void nurLesen() throws Exception {
        mvc.perform(post("/api/emails/spam-auswertung").with(csrf()))
                .andExpect(status().isMethodNotAllowed());
    }
}
