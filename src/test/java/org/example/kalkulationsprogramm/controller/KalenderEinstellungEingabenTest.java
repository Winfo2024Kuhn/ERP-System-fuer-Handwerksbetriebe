package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.example.kalkulationsprogramm.repository.SichtregelRepository;
import org.example.kalkulationsprogramm.service.sichtregel.SichtregelVerwaltung;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageAntwortFrist;
import org.example.kalkulationsprogramm.service.terminkalender.KalenderEinstellungService;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Einstellungen → Kalender mit echter Prüfung (Service und Sichtregel-Verwaltung echt, nur Speicher ersetzt):
 * SQL-Injection, XSS, ungültige Abteilungen, überlange Werte – immer 400 mit {message}, nie gespeichert.
 */
@WebMvcTest(controllers = KalenderEinstellungController.class)
@Import({ SecurityConfig.class, KalenderEinstellungService.class, SichtregelVerwaltung.class,
        KalenderEinstellungEingabenTest.Beans.class })
class KalenderEinstellungEingabenTest {

    @TestConfiguration
    static class Beans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }

        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-14T08:00:00Z"), ZoneId.of("Europe/Berlin"));
        }
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean private AnfrageAntwortFrist antwortFrist;
    @MockitoBean private SichtregelRepository sichtregelRepository;
    @MockitoBean private AbteilungRepository abteilungRepository;

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(users);
    }

    private static FrontendUserPrincipal admin() {
        return new FrontendUserPrincipal(70L, "max", "Max Mustermann", "", true, Set.of(FrontendUserRole.ADMIN));
    }

    private void erwarte400(String body, String meldung) throws Exception {
        mvc.perform(put("/api/kalender/einstellungen").with(user(admin())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(meldung))
                .andExpect(content().string(Matchers.not(Matchers.containsString("<script>"))));
    }

    private static String regel(String artJson, String ids) {
        return "{\"sichtregeln\":[{\"art\":" + artJson + ",\"nurAbteilungen\":true,\"abteilungIds\":" + ids + "}]}";
    }

    @Test
    void sqlInjectionXssUndUeberlangeArt_400UnbekannteArt() throws Exception {
        erwarte400(regel("\"'; DROP TABLE sichtregel; --\"", "[1]"), "Unbekannte Art im Kalender.");
        erwarte400(regel("\"<script>alert(1)</script>\"", "[1]"), "Unbekannte Art im Kalender.");
        erwarte400(regel("\"" + "A".repeat(10_001) + "\"", "[1]"), "Unbekannte Art im Kalender.");
        erwarte400(regel("null", "[1]"), "Unbekannte Art im Kalender.");
        verify(sichtregelRepository, never()).save(any());
    }

    @Test
    void ungueltigeAbteilungen_400() throws Exception {
        for (String ids : new String[] { "[0]", "[-1]", "[" + Long.MAX_VALUE + "]", "[null]" }) {
            erwarte400(regel("\"KRANKHEIT\"", ids), "Unbekannte Abteilung.");
        }
        verify(sichtregelRepository, never()).save(any());
    }

    @Test
    void unsinnigeFrist_400() throws Exception {
        erwarte400("{\"anfrageFrist\":{\"aktiv\":true,\"vonWerktage\":0,\"bisWerktage\":4}}",
                "Die Frist muss zwischen 1 und 30 Werktagen liegen.");
        erwarte400("{\"anfrageFrist\":{\"aktiv\":true,\"vonWerktage\":3,\"bisWerktage\":" + Integer.MAX_VALUE + "}}",
                "Die Frist muss zwischen 1 und 30 Werktagen liegen.");
        erwarte400("{\"anfrageFrist\":{\"aktiv\":true,\"vonWerktage\":5,\"bisWerktage\":4}}",
                "‚Von‘ darf nicht größer als ‚Bis‘ sein.");
        verify(antwortFrist, never()).speichere(any());
    }

    @Test
    void vorschau_ueberlangerOderXssWert_400() throws Exception {
        mvc.perform(get("/api/kalender/anfrage-frist/vorschau").param("bisWerktage", "9".repeat(10_001))
                        .with(user(admin())))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/kalender/anfrage-frist/vorschau").param("bisWerktage", "<script>alert(1)</script>")
                        .with(user(admin())))
                .andExpect(status().isBadRequest());
    }
}
