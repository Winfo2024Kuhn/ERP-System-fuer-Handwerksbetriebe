package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.dto.kalender.AnfrageFristDto;
import org.example.kalkulationsprogramm.dto.kalender.AnfrageFristVorschauDto;
import org.example.kalkulationsprogramm.dto.kalender.KalenderEinstellungenDto;
import org.example.kalkulationsprogramm.dto.kalender.KalenderSichtregelDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.terminkalender.KalenderEinstellungService;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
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

/** Einstellungen → Kalender: nur Admins, CSRF, 400 als {message}. */
@WebMvcTest(controllers = KalenderEinstellungController.class)
@Import({ SecurityConfig.class, KalenderEinstellungControllerTest.EchteFilterBeans.class })
class KalenderEinstellungControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String BODY = """
            {"anfrageFrist":{"aktiv":true,"vonWerktage":3,"bisWerktage":4},
             "sichtregeln":[{"art":"KRANKHEIT","nurAbteilungen":true,"abteilungIds":[2,5]}]}""";

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean private KalenderEinstellungService service;

    private final KalenderEinstellungenDto stand = new KalenderEinstellungenDto(new AnfrageFristDto(true, 3, 4),
            List.of(new KalenderSichtregelDto("URLAUB", false, List.of()),
                    new KalenderSichtregelDto("KRANKHEIT", true, List.of(2L, 5L))));

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(users);
    }

    private static FrontendUserPrincipal anmeldung(FrontendUserRole rolle) {
        return new FrontendUserPrincipal(70L, "max", "Max Mustermann", "", true, Set.of(rolle));
    }

    @Test
    void ohneAnmeldung_401() throws Exception {
        mvc.perform(get("/api/kalender/einstellungen")).andExpect(status().isUnauthorized());
    }

    @Test
    void nichtAdmin_403_auchVorschauUndSpeichern() throws Exception {
        mvc.perform(get("/api/kalender/einstellungen").with(user(anmeldung(FrontendUserRole.USER))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/kalender/anfrage-frist/vorschau").with(user(anmeldung(FrontendUserRole.USER))))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/kalender/einstellungen").with(user(anmeldung(FrontendUserRole.USER))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verify(service, never()).speichere(any());
    }

    @Test
    void admin_liest() throws Exception {
        when(service.lese()).thenReturn(stand);
        mvc.perform(get("/api/kalender/einstellungen").with(user(anmeldung(FrontendUserRole.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anfrageFrist.bisWerktage").value(4))
                .andExpect(jsonPath("$.sichtregeln[1].art").value("KRANKHEIT"))
                .andExpect(jsonPath("$.sichtregeln[1].abteilungIds[1]").value(5));
    }

    @Test
    void admin_speichert_ohneCsrf403() throws Exception {
        mvc.perform(put("/api/kalender/einstellungen").with(user(anmeldung(FrontendUserRole.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verify(service, never()).speichere(any());
    }

    @Test
    void admin_speichert() throws Exception {
        when(service.speichere(any())).thenReturn(stand);
        mvc.perform(put("/api/kalender/einstellungen").with(user(anmeldung(FrontendUserRole.ADMIN))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anfrageFrist.aktiv").value(true));
    }

    @Test
    void ungueltigeEingabe_400MitMeldung() throws Exception {
        when(service.speichere(any())).thenThrow(new UngueltigeEingabeException("‚Von‘ darf nicht größer als ‚Bis‘ sein."));
        mvc.perform(put("/api/kalender/einstellungen").with(user(anmeldung(FrontendUserRole.ADMIN))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("‚Von‘ darf nicht größer als ‚Bis‘ sein."));
    }

    @Test
    void vorschau() throws Exception {
        when(service.vorschau(2)).thenReturn(new AnfrageFristVorschauDto(LocalDate.of(2026, 12, 16)));
        mvc.perform(get("/api/kalender/anfrage-frist/vorschau").param("bisWerktage", "2")
                        .with(user(anmeldung(FrontendUserRole.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.beispielDatum").value("2026-12-16"));
    }

    @Test
    void vorschau_unsinnigerWert_400() throws Exception {
        mvc.perform(get("/api/kalender/anfrage-frist/vorschau").param("bisWerktage", "'; DROP TABLE x; --")
                        .with(user(anmeldung(FrontendUserRole.ADMIN))))
                .andExpect(status().isBadRequest());
    }
}
