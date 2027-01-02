package org.example.kalkulationsprogramm.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.controller.SpaErrorController;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.BDDMockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.RequestDispatcher;

/**
 * Versprechen an Erweiterungen (docs/ERWEITERUNGEN.md): Diese Adressen sind ohne jede Aenderung an
 * der SecurityConfig geschuetzt, und ihre Seiten lassen sich direkt aufrufen und neu laden.
 */
@WebMvcTest(controllers = { ErweiterungAdressenSecurityTest.BeispielController.class, SpaErrorController.class },
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, ErweiterungAdressenSecurityTest.BeispielController.class,
        ErweiterungAdressenSecurityTest.FilterBeans.class })
class ErweiterungAdressenSecurityTest {

    private static final String OFFEN = "/api/erweiterungen/beispiel/plan";
    private static final String NUR_ADMIN = "/api/admin/erweiterungen/beispiel/plan";
    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";

    @TestConfiguration
    static class FilterBeans {
        @Bean CloudflareAccessJwtFilter cloudflareAccessJwtFilter() { return new CloudflareAccessJwtFilter(); }
    }

    @RestController
    static class BeispielController {
        @GetMapping({ OFFEN, NUR_ADMIN }) String lesen() { return "[]"; }
        @PostMapping({ OFFEN, NUR_ADMIN }) String speichern() { return "{}"; }
    }

    @Autowired MockMvc mvc;
    @MockitoBean FrontendUserDetailsService users;
    @MockitoBean AnmeldeCodes anmeldeCodes;

    @BeforeEach
    void grunddaten() {
        SitzungsRechteImTest.rechteUnveraendert(users);
        Mitarbeiter handy = new Mitarbeiter();
        handy.setId(7L);
        BDDMockito.given(anmeldeCodes.findeAktiven(TOKEN)).willReturn(Optional.of(handy));
    }

    private static RequestPostProcessor pc(FrontendUserRole rolle) {
        return user(new FrontendUserPrincipal(70L, "max", "Max Mustermann", "", true, Set.of(rolle)));
    }

    @ParameterizedTest
    @ValueSource(strings = { OFFEN, NUR_ADMIN })
    @DisplayName("Ohne Anmeldung und mit dem Handy-Code 401")
    void ohneAnmeldung(String pfad) throws Exception {
        mvc.perform(get(pfad)).andExpect(status().isUnauthorized());
        mvc.perform(post(pfad).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(get(pfad).header("X-Auth-Token", TOKEN)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("/api/erweiterungen: jeder Angemeldete")
    void angemeldet() throws Exception {
        mvc.perform(get(OFFEN).with(pc(FrontendUserRole.USER))).andExpect(status().isOk());
        mvc.perform(post(OFFEN).with(pc(FrontendUserRole.USER)).with(csrf())).andExpect(status().isOk());
    }

    @Test
    @DisplayName("/api/admin/erweiterungen: nur Admins, sonst 403")
    void nurAdmin() throws Exception {
        mvc.perform(get(NUR_ADMIN).with(pc(FrontendUserRole.USER))).andExpect(status().isForbidden());
        mvc.perform(post(NUR_ADMIN).with(pc(FrontendUserRole.USER)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get(NUR_ADMIN).with(pc(FrontendUserRole.ADMIN))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = { OFFEN, NUR_ADMIN })
    @DisplayName("Schreiben ohne CSRF-Token 403, auch fuer Admins")
    void csrfPflicht(String pfad) throws Exception {
        mvc.perform(post(pfad).with(pc(FrontendUserRole.ADMIN))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = { "/erweiterungen/beispiel/plan", "/erweiterungen/beispiel/plan/5/bearbeiten" })
    @DisplayName("Seite direkt aufrufen oder neu laden: index.html, ohne Anmeldung erst zur Anmeldeseite")
    void seiteNeuLaden(String seite) throws Exception {
        mvc.perform(get(seite).accept(MediaType.TEXT_HTML))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "/login?weiter=" + seite.replace("/", "%2F")));
        // Kein Controller, keine Datei: 404. Der Server ruft damit /error auf, MockMvc tut das nicht selbst.
        mvc.perform(get(seite).accept(MediaType.TEXT_HTML).with(pc(FrontendUserRole.USER)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/error").accept(MediaType.TEXT_HTML)
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, seite))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));
    }
}
