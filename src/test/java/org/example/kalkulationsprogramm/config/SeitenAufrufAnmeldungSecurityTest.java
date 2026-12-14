package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Seitenaufruf ohne Anmeldung durch die echten Security-Ketten: Wer eine Seite direkt im Browser
 * aufruft (Adresse, Lesezeichen, Neuladen), landet auf der Anmeldeseite und danach wieder auf der
 * gewünschten Seite. API-Aufrufe und Dateien bekommen weiter 401 als JSON.
 */
@WebMvcTest(controllers = SeitenAufrufAnmeldungSecurityTest.ProbeController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({SecurityConfig.class, SeitenAufrufAnmeldungSecurityTest.ProbeController.class,
        SeitenAufrufAnmeldungSecurityTest.FilterBeans.class})
class SeitenAufrufAnmeldungSecurityTest {

    private static final String BROWSER_ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";

    @TestConfiguration
    static class FilterBeans {
        @Bean CloudflareAccessJwtFilter cloudflareAccessJwtFilter() { return new CloudflareAccessJwtFilter(); }
    }

    @RestController
    static class ProbeController {
        @GetMapping("/kalender") String kalender() { return "seite"; }
        @GetMapping("/api/kalender") String apiKalender() { return "[]"; }
    }

    @Autowired MockMvc mvc;
    @MockitoBean FrontendUserDetailsService users;
    @MockitoBean MitarbeiterRepository mitarbeiter;

    private static MockHttpServletRequestBuilder seite(String pfad) {
        return get(pfad).header(HttpHeaders.ACCEPT, BROWSER_ACCEPT);
    }

    @Test
    @DisplayName("Seitenaufruf ohne Anmeldung → 302 auf /login mit Ziel, nicht zwischenspeichern")
    void seitenaufrufLeitetAufLoginWeiter() throws Exception {
        mvc.perform(seite("/kalender"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "/login?weiter=%2Fkalender"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, Matchers.containsString("no-store")));
    }

    @Test
    @DisplayName("HEAD verhält sich wie GET")
    void headLeitetAuchWeiter() throws Exception {
        mvc.perform(head("/kalender").header(HttpHeaders.ACCEPT, "text/html"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "/login?weiter=%2Fkalender"));
    }

    @Test
    @DisplayName("Query bleibt im Ziel erhalten, kodiert")
    void queryImZiel() throws Exception {
        mvc.perform(seite("/projekte?id=5"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "/login?weiter=%2Fprojekte%3Fid%3D5"));
    }

    @Test
    @DisplayName("Skript- und SQL-Zeichen in der Query landen nur kodiert in Location")
    void sonderzeichenNurKodiert() throws Exception {
        MvcResult ergebnis = mvc.perform(seite("/kalender")
                        .queryParam("q", "<script>alert(1)</script>")
                        .queryParam("s", "'; DROP TABLE x; --"))
                .andExpect(status().isFound())
                .andReturn();
        assertThat(ergebnis.getResponse().getHeader(HttpHeaders.LOCATION))
                .startsWith("/login?weiter=%2Fkalender%3F")
                .doesNotContain("<", ">", "'", " ", ";");
    }

    @Test
    @DisplayName("Kontextpfad steht vor /login")
    void kontextpfad() throws Exception {
        mvc.perform(seite("/erp/kalender").contextPath("/erp"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "/erp/login?weiter=%2Fkalender"));
    }

    /**
     * Offene Weiterleitung: {@code //boese.example/x} oder {@code /\boese.example} (auch kodiert) weist
     * schon die Firewall von Spring Security mit 400 ab, bevor der Entry Point läuft – es gibt keine
     * Weiterleitung. Die zweite Schutzschicht (Zielprüfung in {@link SeitenAufrufAnmeldung}) prüft
     * {@code SeitenAufrufAnmeldungTest}; durch die Ketten zeigt sie {@link #ueberlangerPfad()}.
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"//boese.example/x", "/\\boese.example", "/%2F%2Fboese.example", "/%5Cboese.example"})
    @DisplayName("Fremde Adresse als Ziel → von der Firewall mit 400 abgewiesen, keine Weiterleitung")
    void keineOffeneWeiterleitung(String pfad) throws Exception {
        mvc.perform(seite("/platzhalter").with(request -> {
                    request.setRequestURI(pfad);
                    return request;
                }))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));
    }

    @Test
    @DisplayName("Überlanger Pfad → /login ohne Ziel")
    void ueberlangerPfad() throws Exception {
        mvc.perform(seite("/" + "a".repeat(2100)))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "/login"));
    }

    @Test
    @DisplayName("Seite per fetch mit Accept JSON → 401 JSON wie bisher")
    void fetchMitJsonBekommt401() throws Exception {
        pruefe401Json(mvc.perform(get("/kalender").accept(MediaType.APPLICATION_JSON)).andReturn());
    }

    @Test
    @DisplayName("API mit Accept text/html → 401 JSON wie bisher")
    void apiBekommt401AuchMitHtml() throws Exception {
        pruefe401Json(mvc.perform(seite("/api/kalender")).andReturn());
    }

    @Test
    @DisplayName("Datei mit Endung → 401 JSON, keine Weiterleitung")
    void dateiBekommt401() throws Exception {
        pruefe401Json(mvc.perform(seite("/irgendwas.png")).andReturn());
    }

    @Test
    @DisplayName("POST auf eine Seite → 401 JSON, keine Weiterleitung")
    void postBekommt401() throws Exception {
        pruefe401Json(mvc.perform(post("/kalender").with(csrf()).header(HttpHeaders.ACCEPT, BROWSER_ACCEPT)).andReturn());
    }

    @Test
    @DisplayName("Öffentliche Dateien unter /assets bleiben ohne Anmeldung erreichbar, ohne Weiterleitung")
    void assetsOhneWeiterleitung() throws Exception {
        MvcResult ergebnis = mvc.perform(seite("/assets/x.js")).andReturn();
        assertThat(ergebnis.getResponse().getStatus()).isNotIn(302, 401, 403);
        assertThat(ergebnis.getResponse().getHeader(HttpHeaders.LOCATION)).isNull();
    }

    @Test
    @DisplayName("Handy-App-Seiten verhalten sich wie bisher (offen, keine Weiterleitung)")
    void zeiterfassungUnveraendert() throws Exception {
        MvcResult ergebnis = mvc.perform(seite("/zeiterfassung/start")).andReturn();
        assertThat(ergebnis.getResponse().getStatus()).isNotIn(302, 401, 403);
        assertThat(ergebnis.getResponse().getHeader(HttpHeaders.LOCATION)).isNull();
    }

    @Test
    @DisplayName("Handy-App-API ohne Anmeldung: weiter 401 mit eigener Meldung der Handy-Kette")
    void zeiterfassungApiUnveraendert() throws Exception {
        mvc.perform(seite("/api/zeiterfassung/projekte"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    @DisplayName("Angemeldet: Seite wird ausgeliefert, keine Weiterleitung")
    void angemeldetKeineWeiterleitung() throws Exception {
        mvc.perform(seite("/kalender").with(user("max.mustermann").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION));
    }

    @Test
    @DisplayName("Angemeldet ohne Recht: 403 bleibt 403 (accessDeniedHandler unverändert)")
    void verweigertBleibt403() throws Exception {
        mvc.perform(get("/api/bwa").with(user("max.mustermann").roles("USER")).header(HttpHeaders.ACCEPT, BROWSER_ACCEPT))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Zugriff verweigert."));
    }

    private static void pruefe401Json(MvcResult ergebnis) throws Exception {
        assertThat(ergebnis.getResponse().getStatus()).isEqualTo(401);
        assertThat(ergebnis.getResponse().getHeader(HttpHeaders.LOCATION)).isNull();
        assertThat(ergebnis.getResponse().getContentType()).startsWith("application/json");
        assertThat(ergebnis.getResponse().getContentAsString())
                .contains("\"success\":false")
                .contains("\"message\":\"Nicht authentifiziert.\"");
    }
}
