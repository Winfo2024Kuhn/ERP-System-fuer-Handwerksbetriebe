package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.lieferantansprechpartner.LieferantEmailDomains;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code GET /api/lieferanten/{id}/email-domains} über die echte {@link SecurityConfig} und den echten
 * {@link LieferantEmailDomains}: Anmeldung, Handy-Token, ungültige IDs, unbekannter Lieferant, Antwort.
 */
@WebMvcTest(LieferantEmailDomainsController.class)
@Import({ SecurityConfig.class, LieferantEmailDomains.class, LieferantEmailDomainsControllerTest.EchteFilterBeans.class })
class LieferantEmailDomainsControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String PFAD = "/api/lieferanten/7/email-domains";
    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";

    @Autowired MockMvc mvc;

    @MockitoBean LieferantAnsprechpartnerRepository ansprechpartnerRepository;
    @MockitoBean LieferantenRepository lieferantenRepository;
    @MockitoBean org.example.kalkulationsprogramm.service.EigeneMailDomains eigeneMailDomains;
    @MockitoBean org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean FrontendUserDetailsService frontendUserDetailsService;

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(frontendUserDetailsService);
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(7L);
        lieferant.setKundenEmails(new ArrayList<>(List.of("info@musterstahl.example")));
        given(lieferantenRepository.findById(7L)).willReturn(Optional.of(lieferant));
        given(ansprechpartnerRepository.findeAdressenVonLieferant(7L)).willReturn(List.of(
                new org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerAdresse(
                        7L, "max@musterstahl-handel.example", "Innendienst")));
    }

    private static RequestPostProcessor buero() {
        return user(new FrontendUserPrincipal(1L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.USER)));
    }

    @Test
    @DisplayName("Liefert die Domains, Haupt-E-Mail zuerst")
    void domains() throws Exception {
        mvc.perform(get(PFAD).with(buero()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.domains[0]").value("musterstahl.example"))
                .andExpect(jsonPath("$.domains[1]").value("musterstahl-handel.example"))
                .andExpect(jsonPath("$.domains.length()").value(2));
    }

    @Test
    @DisplayName("Ohne Anmeldung → 401; Handy-Token → 403")
    void rechte() throws Exception {
        mvc.perform(get(PFAD)).andExpect(status().isUnauthorized());
        Mitarbeiter m = new Mitarbeiter();
        m.setId(5L);
        m.setAktiv(true);
        given(anmeldeCodes.findeAktiven(TOKEN)).willReturn(Optional.of(m));
        mvc.perform(get(PFAD).with(request -> {
            request.setRemoteAddr("127.2.0.1");
            request.setParameter("token", TOKEN);
            return request;
        })).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Unbekannter Lieferant → 404 mit Meldung; ungültige ID → 400")
    void fehler() throws Exception {
        given(lieferantenRepository.findById(8L)).willReturn(Optional.empty());
        mvc.perform(get("/api/lieferanten/8/email-domains").with(buero()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Lieferant nicht gefunden."));
        for (String id : List.of("0", "-1", "abc", "'; DROP TABLE lieferanten; --")) {
            mvc.perform(get("/api/lieferanten/" + id + "/email-domains").with(buero()))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("Sehr große ID → 404, keine Abfrage der Ansprechpartner")
    void grosseId() throws Exception {
        given(lieferantenRepository.findById(Long.MAX_VALUE)).willReturn(Optional.empty());
        mvc.perform(get("/api/lieferanten/" + Long.MAX_VALUE + "/email-domains").with(buero()))
                .andExpect(status().isNotFound());
        verifyNoInteractions(ansprechpartnerRepository);
    }
}
