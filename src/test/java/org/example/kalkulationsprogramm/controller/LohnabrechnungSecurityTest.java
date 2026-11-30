package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.LohnabrechnungService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lohnabrechnungen vom Steuerberater sind Lohndaten: alle Endpunkte nur für Admins. */
@WebMvcTest(LohnabrechnungController.class)
@Import({SecurityConfig.class, LohnabrechnungSecurityTest.Filters.class})
class LohnabrechnungSecurityTest {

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
    @MockitoBean private LohnabrechnungService service;

    private static List<RequestBuilder> alleEndpunkte() {
        return List.of(
                get("/api/lohnabrechnungen/mitarbeiter/1"),
                get("/api/lohnabrechnungen/jahr/2026"),
                get("/api/lohnabrechnungen/steuerberater/1/jahr/2026"),
                get("/api/lohnabrechnungen/jahre"),
                get("/api/lohnabrechnungen/1"),
                get("/api/lohnabrechnungen/1/download"),
                delete("/api/lohnabrechnungen/1").with(csrf()));
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        for (RequestBuilder anfrage : alleEndpunkte()) {
            mvc.perform(anfrage).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void nichtAdmin403() throws Exception {
        for (RequestBuilder anfrage : alleEndpunkte()) {
            mvc.perform(anfrage).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarf() throws Exception {
        mvc.perform(get("/api/lohnabrechnungen/jahre")).andExpect(status().isOk());
        mvc.perform(get("/api/lohnabrechnungen/jahr/2026")).andExpect(status().isOk());
    }
}
