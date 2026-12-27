package org.example.kalkulationsprogramm.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.UrlaubInKrankheitDto;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.KrankheitVorschlagDto;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.AttestUndGespraech;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitVorschlaege;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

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
            "GET,/api/langzeitkrankmeldungen/vorschlaege",
            "POST,/api/langzeitkrankmeldungen/42/gespraech-angeboten?version=3",
            "POST,/api/langzeitkrankmeldungen/42/urlaub-zurueckgeben?version=3",
            "GET,/api/langzeitkrankmeldungen/urlaubs-hinweise?mitarbeiterId=8&von=2026-10-01&bis=2026-10-02" })
    @interface JederPcEndpunkt { }

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private AnmeldeCodes anmeldeCodes;
    @MockitoBean private ZeiterfassungSichtbarkeitService zeiterfassung;
    @MockitoBean private LangzeitkrankmeldungService krankmeldungen;
    @MockitoBean private UrlaubsantragService antraege;
    @MockitoBean private KrankheitVorschlaege vorschlaege;
    @MockitoBean private AttestUndGespraech attestUndGespraech;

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
        verifyNoInteractions(krankmeldungen, antraege, vorschlaege, attestUndGespraech);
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
        verifyNoInteractions(krankmeldungen, antraege, vorschlaege, attestUndGespraech);
    }

    @JederPcEndpunkt
    @DisplayName("Handy-Zugang erreicht keinen PC-Endpunkt")
    void handyNichtAmPcEndpunkt(String methode, String pfad) throws Exception {
        mvc.perform(aufruf(methode, pfad).header("X-Auth-Token", TOKEN).with(csrf())).andExpect(status().isUnauthorized());
        verifyNoInteractions(krankmeldungen, antraege, vorschlaege, attestUndGespraech);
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
        for (String klick : List.of("gespraech-angeboten", "urlaub-zurueckgeben")) {
            String pfad = "/api/langzeitkrankmeldungen/{id}/" + klick;
            mvc.perform(post(pfad + "?version=3", 42).with(admin)).andExpect(status().isForbidden());
            mvc.perform(post(pfad + "?version=3", "1' OR 1=1 --").with(admin).with(csrf())).andExpect(status().isBadRequest());
            mvc.perform(post(pfad + "?version=<script>", 42).with(admin).with(csrf())).andExpect(status().isBadRequest());
            mvc.perform(post(pfad, 42).with(admin).with(csrf())).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(krankmeldungen, attestUndGespraech);
    }

    @Test
    @DisplayName("Neue Endpunkte: Felder wie vereinbart, 400, 404 und 409 mit Klartext")
    void neueEndpunkte() throws Exception {
        var admin = user(pc(FrontendUserRole.ADMIN));
        given(vorschlaege.liste()).willReturn(List.of(new KrankheitVorschlagDto(7L, "Max Mustermann", LocalDate.of(2026, 11, 2), 30)));
        mvc.perform(get("/api/langzeitkrankmeldungen/vorschlaege").with(admin)).andExpect(status().isOk()).andExpect(content().json("""
                [{"mitarbeiterId":7,"mitarbeiterName":"Max Mustermann","beginn":"2026-11-02","tage":30}]""", JsonCompareMode.STRICT));

        LangzeitkrankmeldungDto dto = new LangzeitkrankmeldungDto();
        dto.setUrlaubInKrankheit(new UrlaubInKrankheitDto(2, LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 6)));
        given(krankmeldungen.toDto(any(), eq(true))).willReturn(dto);
        String klick = "/api/langzeitkrankmeldungen/{id}/urlaub-zurueckgeben?version=3";
        mvc.perform(post(klick, 42).with(admin).with(csrf())).andExpect(status().isOk()).andExpect(content().json("""
                {"krankheitstageBis":null,"bemFaellig":false,"bemAngebotenAm":null,"attestBestaetigtAm":null,"hinweise":[],
                "urlaubInKrankheit":{"tage":2,"von":"2026-11-05","bis":"2026-11-06"}}"""));
        willThrow(new UngueltigeEingabeException("Kein Urlaub.")).given(attestUndGespraech).urlaubZurueckgeben(43L, 3L);
        willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Weg.")).given(attestUndGespraech).urlaubZurueckgeben(44L, 3L);
        willThrow(new ObjectOptimisticLockingFailureException(Langzeitkrankmeldung.class, 45L)).given(attestUndGespraech).urlaubZurueckgeben(45L, 3L);
        mvc.perform(post(klick, 43).with(admin).with(csrf())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Kein Urlaub."));
        mvc.perform(post(klick, 44).with(admin).with(csrf())).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Weg."));
        mvc.perform(post(klick, 45).with(admin).with(csrf())).andExpect(status().isConflict()).andExpect(jsonPath("$.message").isNotEmpty());
    }
}
