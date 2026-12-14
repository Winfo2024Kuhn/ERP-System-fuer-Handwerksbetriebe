package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.config.ZeiterfassungSecurityFilter;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.kalender.GeburtstagDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachter;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachterErmittlung;
import org.example.kalkulationsprogramm.service.terminkalender.geburtstag.GeburtstagsKalender;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Geburtstage im Kalender: PC per Sitzung, Handy per Code im Header (nie in der Adresse). Dummy: Max Mustermann. */
@WebMvcTest(controllers = GeburtstagController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, GeburtstagControllerTest.EchteFilterBeans.class })
class GeburtstagControllerTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final LocalDate VON = LocalDate.of(2026, 12, 14);
    private static final LocalDate BIS = LocalDate.of(2026, 12, 20);

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private MitarbeiterRepository mitarbeiterRepository;
    @MockitoBean private org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean private GeburtstagsKalender kalender;
    @MockitoBean private SichtBetrachterErmittlung ermittlung;

    private final SichtBetrachter betrachter = new SichtBetrachter(false, 7L, Set.of());

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(users);
        Mitarbeiter max = new Mitarbeiter();
        max.setId(7L);
        max.setAktiv(true);
        when(anmeldeCodes.findeAktiven(TOKEN)).thenReturn(Optional.of(max));
        when(ermittlung.aus(any())).thenReturn(betrachter);
        when(kalender.geburtstage(VON, BIS, betrachter)).thenReturn(List.of(
                new GeburtstagDto(LocalDate.of(2026, 12, 17), "MITARBEITER", "Max Mustermann", null, 7L, null, null)));
    }

    private static FrontendUserPrincipal anmeldung() {
        return new FrontendUserPrincipal(70L, "max", "Max Mustermann", "", true, Set.of(FrontendUserRole.USER));
    }

    @Test
    void pc_jederAngemeldete_bekommtDieListe() throws Exception {
        mvc.perform(get("/api/kalender/geburtstage").param("von", "2026-12-14").param("bis", "2026-12-20")
                        .with(user(anmeldung())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].datum").value("2026-12-17"))
                .andExpect(jsonPath("$[0].art").value("MITARBEITER"))
                .andExpect(jsonPath("$[0].name").value("Max Mustermann"))
                .andExpect(jsonPath("$[0].mitarbeiterId").value(7))
                .andExpect(jsonPath("$[0].geburtstag").doesNotExist());
    }

    @Test
    void pc_ohneAnmeldung_401() throws Exception {
        mvc.perform(get("/api/kalender/geburtstage").param("von", "2026-12-14").param("bis", "2026-12-20"))
                .andExpect(status().isUnauthorized());
        verify(kalender, never()).geburtstage(any(), any(), any());
    }

    @Test
    void pc_ungueltigesDatum_400_undZuLang_400MitMeldung() throws Exception {
        mvc.perform(get("/api/kalender/geburtstage").param("von", "'; DROP TABLE kunde; --").param("bis", "2026-12-20")
                        .with(user(anmeldung())))
                .andExpect(status().isBadRequest());
        when(kalender.geburtstage(eq(VON), eq(LocalDate.of(2027, 6, 1)), any()))
                .thenThrow(new UngueltigeEingabeException("Bitte höchstens 100 Tage auf einmal abfragen."));
        mvc.perform(get("/api/kalender/geburtstage").param("von", "2026-12-14").param("bis", "2027-06-01")
                        .with(user(anmeldung())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte höchstens 100 Tage auf einmal abfragen."));
    }

    @Test
    void sqlXssUndUeberlangeDaten_400OhneAbfrage() throws Exception {
        for (String kaputt : new String[] { "1 OR 1=1", "<script>alert(1)</script>", "2026-02-30", "x".repeat(10_001) }) {
            mvc.perform(get("/api/kalender/geburtstage").param("von", kaputt).param("bis", "2026-12-20")
                            .with(user(anmeldung())))
                    .andExpect(status().isBadRequest());
            mvc.perform(get("/api/kalender/mobile/geburtstage").param("von", "2026-12-14").param("bis", kaputt)
                            .header("X-Auth-Token", TOKEN))
                    .andExpect(status().isBadRequest());
        }
        verify(kalender, never()).geburtstage(any(), any(), any());
    }

    @Test
    void handy_mitCodeImHeader() throws Exception {
        mvc.perform(get("/api/kalender/mobile/geburtstage").param("von", "2026-12-14").param("bis", "2026-12-20")
                        .header("X-Auth-Token", TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Max Mustermann"));
    }

    @Test
    void handy_ohneOderMitFalschemCode_401() throws Exception {
        mvc.perform(get("/api/kalender/mobile/geburtstage").param("von", "2026-12-14").param("bis", "2026-12-20"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/kalender/mobile/geburtstage").param("von", "2026-12-14").param("bis", "2026-12-20")
                        .header("X-Auth-Token", "87654321-1234-4234-8234-123456789abc"))
                .andExpect(status().isUnauthorized());
        verify(kalender, never()).geburtstage(any(), any(), any());
    }
}
