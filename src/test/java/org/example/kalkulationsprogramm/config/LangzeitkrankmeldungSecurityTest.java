package org.example.kalkulationsprogramm.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.controller.LangzeitkrankmeldungController;
import org.example.kalkulationsprogramm.controller.LangzeitkrankmeldungMobileController;
import org.example.kalkulationsprogramm.controller.UrlaubsantragController;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.LangzeitkrankmeldungDto;
import org.example.kalkulationsprogramm.service.LangzeitkrankmeldungService;
import org.example.kalkulationsprogramm.service.UrlaubsantragService;
import org.example.kalkulationsprogramm.service.ZeiterfassungSichtbarkeitService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Lange Krankheiten sieht und ändert am PC nur ein Admin; am Handy sieht jeder weiter nur seine eigene Phase. */
@WebMvcTest(controllers = { LangzeitkrankmeldungController.class, UrlaubsantragController.class,
        LangzeitkrankmeldungMobileController.class },
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, LangzeitkrankmeldungSecurityTest.FilterBeans.class })
class LangzeitkrankmeldungSecurityTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final String NUR_ADMIN = "Lange Krankheiten sieht und ändert nur ein Admin.";

    /** Alle PC-Endpunkte rund um lange Krankheiten. */
    @Retention(RetentionPolicy.RUNTIME)
    @ParameterizedTest
    @CsvSource({ "GET,/api/langzeitkrankmeldungen", "GET,/api/langzeitkrankmeldungen?status=BEENDET",
            "GET,/api/langzeitkrankmeldungen/42", "POST,/api/langzeitkrankmeldungen",
            "PUT,/api/langzeitkrankmeldungen/42?version=3",
            "PUT,/api/langzeitkrankmeldungen/42/beenden?ende=2026-10-20&version=3",
            "PUT,/api/langzeitkrankmeldungen/42/oeffnen?version=3",
            "PUT,/api/langzeitkrankmeldungen/42/abbrechen?version=3",
            "POST,/api/langzeitkrankmeldungen/42/phasen?version=3",
            "PUT,/api/langzeitkrankmeldungen/42/phasen/7?version=3",
            "DELETE,/api/langzeitkrankmeldungen/42/phasen/7?version=3",
            "GET,/api/langzeitkrankmeldungen/urlaubs-hinweise?mitarbeiterId=8&von=2026-10-01&bis=2026-10-02" })
    @interface JederPcEndpunkt { }

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private AnmeldeCodes anmeldeCodes;
    @MockitoBean private ZeiterfassungSichtbarkeitService zeiterfassung;
    @MockitoBean private LangzeitkrankmeldungService krankmeldungen;
    @MockitoBean private UrlaubsantragService antraege;

    @TestConfiguration
    static class FilterBeans {
        @Bean CloudflareAccessJwtFilter cloudflareAccessJwtFilter() { return new CloudflareAccessJwtFilter(); }
    }

    @BeforeEach
    void grunddaten() {
        SitzungsRechteImTest.rechteUnveraendert(users);
        given(zeiterfassung.darfZeiterfassungSehen(any())).willReturn(true);
        Mitarbeiter handy = new Mitarbeiter();
        handy.setId(7L);
        handy.setAktiv(true);
        given(anmeldeCodes.findeAktiven(TOKEN)).willReturn(Optional.of(handy));
    }

    private static FrontendUserPrincipal pc(FrontendUserRole rolle) {
        return new FrontendUserPrincipal(70L, "max", "Max Mustermann", "", true, Set.of(rolle));
    }

    private static MockHttpServletRequestBuilder aufruf(String methode, String pfad) {
        return request(HttpMethod.valueOf(methode), pfad).contentType(MediaType.APPLICATION_JSON)
                .content("{\"mitarbeiterId\":8,\"beginn\":\"2026-10-01\",\"typ\":\"KRANKENGELD\",\"vonDatum\":\"2026-11-12\"}");
    }

    @JederPcEndpunkt
    @DisplayName("Mit Zeiterfassungs-Recht, aber ohne Admin-Recht: 403, nichts wird gelesen oder geändert")
    void ohneAdminRecht(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad).with(user(pc(FrontendUserRole.USER))).with(csrf()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(NUR_ADMIN));
        verifyNoInteractions(krankmeldungen, antraege);
    }

    @JederPcEndpunkt
    @DisplayName("Admin darf alles davon")
    void admin(String methode, String pfad) throws Exception {
        Langzeitkrankmeldung meldung = new Langzeitkrankmeldung();
        meldung.setVersion(3L);
        given(krankmeldungen.finde(any())).willReturn(List.of(meldung));
        given(krankmeldungen.findeMitPhasen(42L)).willReturn(meldung);
        given(krankmeldungen.toDto(any(), anyBoolean())).willReturn(new LangzeitkrankmeldungDto());
        mvc.perform(aufruf(methode, pfad).with(user(pc(FrontendUserRole.ADMIN))).with(csrf()))
                .andExpect(status().is2xxSuccessful());
    }

    @JederPcEndpunkt
    @DisplayName("Ohne Anmeldung 401")
    void anonym(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad).with(csrf())).andExpect(status().isUnauthorized());
        verifyNoInteractions(krankmeldungen, antraege);
    }

    @JederPcEndpunkt
    @DisplayName("Handy-Zugang erreicht keinen PC-Endpunkt")
    void handyNichtAmPcEndpunkt(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad).header("X-Auth-Token", TOKEN).with(csrf())).andExpect(status().isUnauthorized());
        verifyNoInteractions(krankmeldungen, antraege);
    }

    @Test
    @DisplayName("Handy: die eigene Phase bleibt sichtbar, auf dem neuen und dem alten Weg")
    void handyEigenePhase() throws Exception {
        given(krankmeldungen.getMobileStand(eq(TOKEN), any())).willReturn(Map.of("phase", "KRANKENGELD"));
        for (String pfad : List.of("/api/zeiterfassung/mein/langzeitkrankmeldung", "/api/zeiterfassung/langzeitkrankmeldung/" + TOKEN)) {
            mvc.perform(get(pfad).header("X-Auth-Token", TOKEN)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.phase").value("KRANKENGELD"));
        }
    }

    @Test
    @DisplayName("Admin: Unsinn als ID oder Datum ergibt 400, Schreiben ohne CSRF-Token 403")
    void ungueltigeEingaben() throws Exception {
        var admin = user(pc(FrontendUserRole.ADMIN));
        mvc.perform(get("/api/langzeitkrankmeldungen/{id}", "1' OR 1=1 --").with(admin)).andExpect(status().isBadRequest());
        mvc.perform(aufruf("PUT", "/api/langzeitkrankmeldungen/42/beenden?ende=<script>&version=3").with(admin).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(aufruf("PUT", "/api/langzeitkrankmeldungen/42/oeffnen?version=3").with(admin)).andExpect(status().isForbidden());
        verifyNoInteractions(krankmeldungen);
    }
}
