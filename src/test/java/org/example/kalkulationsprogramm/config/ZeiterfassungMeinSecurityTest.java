package org.example.kalkulationsprogramm.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.controller.HandyProfilController;
import org.example.kalkulationsprogramm.controller.LangzeitkrankmeldungMobileController;
import org.example.kalkulationsprogramm.controller.ZeiterfassungApiController;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.service.LangzeitkrankmeldungService;
import org.example.kalkulationsprogramm.service.MitarbeiterService;
import org.example.kalkulationsprogramm.service.zeiterfassung.Buchungszeitfenster;
import org.example.kalkulationsprogramm.service.zeiterfassung.HandyBuchungenAnzeige;
import org.example.kalkulationsprogramm.service.zeiterfassung.StempelService;
import org.example.kalkulationsprogramm.service.zeiterfassung.ZeiterfassungAuswahlService;
import org.example.kalkulationsprogramm.service.zeiterfassung.ZeiterfassungSaldoService;
import org.example.kalkulationsprogramm.service.ZeiterfassungLieferantenService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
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

import jakarta.servlet.http.Cookie;

/**
 * Neue Handy-Adressen ohne Code in der Adresse ({@code /api/zeiterfassung/mein/*}): Ausweis nur Header
 * (oder Cookie bei GET), Mitarbeiter aus der geprüften Anmeldung, ohne Handy-Anmeldung 403.
 */
@WebMvcTest(controllers = { ZeiterfassungApiController.class, LangzeitkrankmeldungMobileController.class,
        HandyProfilController.class },
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({ SecurityConfig.class, ZeiterfassungMeinSecurityTest.FilterBeans.class })
class ZeiterfassungMeinSecurityTest {

    private static final String CODE = "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b";
    private static final String FREMDER_CODE = "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d";

    @TestConfiguration
    static class FilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired
    MockMvc mvc;
    @MockitoBean
    FrontendUserDetailsService users;
    @MockitoBean
    AnmeldeCodes anmeldeCodes;
    @MockitoBean
    ZeiterfassungAuswahlService auswahl;
    @MockitoBean
    StempelService stempel;
    @MockitoBean
    HandyBuchungenAnzeige anzeige;
    @MockitoBean
    Buchungszeitfenster buchungszeitfenster;
    @MockitoBean
    ZeiterfassungSaldoService saldo;
    @MockitoBean
    ZeiterfassungLieferantenService lieferanten;
    @MockitoBean
    LangzeitkrankmeldungService langzeitkrank;
    @MockitoBean
    MitarbeiterService mitarbeiterService;

    @BeforeEach
    void maxMustermann() {
        Mitarbeiter max = new Mitarbeiter();
        max.setId(7L);
        max.setAktiv(true);
        given(anmeldeCodes.findeAktiven(CODE)).willReturn(Optional.of(max));
        given(anmeldeCodes.findeAktiven(CODE.toUpperCase())).willReturn(Optional.of(max));
    }

    @Test
    void heuteKommtMitDemGepruefterCodeAusDemHeader() throws Exception {
        given(anzeige.getHeuteGearbeitet(CODE)).willReturn(Map.of("stunden", 3.5));

        mvc.perform(get("/api/zeiterfassung/mein/heute").header("X-Auth-Token", CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stunden").value(3.5));
    }

    @Test
    void alleNeuenAdressenLiefernDieselbenAntwortenWieDieAlten() throws Exception {
        given(auswahl.getArbeitsgaengeByMitarbeiterToken(CODE)).willReturn(Optional.of(List.of()));
        given(anzeige.getAktiveBuchung(CODE)).willReturn(Optional.empty());
        given(saldo.getSaldo(CODE, 2026, 11, true)).willReturn(Map.of("jahr", 2026));
        given(anzeige.getBuchungenByDatum(CODE, LocalDate.of(2026, 11, 3))).willReturn(List.of(Map.of("id", 1)));
        given(saldo.getUrlaubsverfallWarnung(CODE)).willReturn(Map.of());
        given(buchungszeitfenster.getBuchungszeitfenster(CODE)).willReturn(Map.of("von", "06:00"));
        given(langzeitkrank.getMobileStand(eq(CODE), any())).willReturn(Map.of());

        String[][] paare = {
                { "/api/zeiterfassung/mein/arbeitsgaenge", "/api/zeiterfassung/arbeitsgaenge/" + CODE },
                { "/api/zeiterfassung/mein/aktiv", "/api/zeiterfassung/aktiv/" + CODE },
                { "/api/zeiterfassung/mein/saldo?jahr=2026&monat=11&gesamtBisHeute=true",
                        "/api/zeiterfassung/saldo/" + CODE + "?jahr=2026&monat=11&gesamtBisHeute=true" },
                { "/api/zeiterfassung/mein/buchungen?datum=2026-11-03", "/api/zeiterfassung/buchungen/" + CODE + "?datum=2026-11-03" },
                { "/api/zeiterfassung/mein/urlaubsverfall", "/api/zeiterfassung/urlaubsverfall/" + CODE },
                { "/api/zeiterfassung/mein/buchungszeitfenster", "/api/zeiterfassung/buchungszeitfenster/" + CODE },
                { "/api/zeiterfassung/mein/langzeitkrankmeldung", "/api/zeiterfassung/langzeitkrankmeldung/" + CODE },
        };
        for (String[] paar : paare) {
            String neu = mvc.perform(get(paar[0]).header("X-Auth-Token", CODE))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            String alt = mvc.perform(get(paar[1]).header("X-Auth-Token", CODE))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            org.assertj.core.api.Assertions.assertThat(neu).as(paar[0]).isEqualTo(alt);
        }
    }

    @Test
    void ohneArbeitsgaengeAuchNeu404() throws Exception {
        given(auswahl.getArbeitsgaengeByMitarbeiterToken(CODE)).willReturn(Optional.empty());

        mvc.perform(get("/api/zeiterfassung/mein/arbeitsgaenge").header("X-Auth-Token", CODE))
                .andExpect(status().isNotFound());
    }

    @Test
    void altePfadeMitCodeFunktionierenWeiter() throws Exception {
        given(anzeige.getHeuteGearbeitet(CODE)).willReturn(Map.of("stunden", 1));

        mvc.perform(get("/api/zeiterfassung/heute/" + CODE)).andExpect(status().isOk());
        mvc.perform(get("/api/zeiterfassung/heute/" + CODE).param("token", CODE)).andExpect(status().isOk());
    }

    @Test
    void cookieReichtFuerGet() throws Exception {
        given(anzeige.getHeuteGearbeitet(CODE)).willReturn(Map.of("stunden", 2));

        mvc.perform(get("/api/zeiterfassung/mein/heute").cookie(new Cookie("ze_token", CODE)))
                .andExpect(status().isOk());
    }

    @Test
    void profilKommtAusDerAnmeldungOhneLohnUndOhneCode() throws Exception {
        MitarbeiterDto dto = new MitarbeiterDto();
        dto.setId(7L);
        dto.setVorname("Max");
        dto.setNachname("Mustermann");
        dto.setStundenlohn(new java.math.BigDecimal("25.00"));
        dto.setHatAnmeldeCode(true);
        given(mitarbeiterService.findById(7L)).willReturn(Optional.of(dto));

        for (String adresse : new String[] { "/api/zeiterfassung/mein/profil", "/api/mitarbeiter/by-token/" + CODE }) {
            mvc.perform(get(adresse).header("X-Auth-Token", CODE))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(7))
                    .andExpect(jsonPath("$.vorname").value("Max"))
                    .andExpect(jsonPath("$.hatAnmeldeCode").value(true))
                    .andExpect(jsonPath("$.stundenlohn").doesNotExist())
                    .andExpect(jsonPath("$.loginToken").doesNotExist());
        }
    }

    @Test
    void grossgeschriebenerCodeMeldetAuchAn() throws Exception {
        MitarbeiterDto dto = new MitarbeiterDto();
        dto.setId(7L);
        given(mitarbeiterService.findById(7L)).willReturn(Optional.of(dto));

        mvc.perform(get("/api/zeiterfassung/mein/profil").header("X-Auth-Token", CODE.toUpperCase()))
                .andExpect(status().isOk());
    }

    @Test
    void ohneOderMitFalschemCode401() throws Exception {
        given(anmeldeCodes.findeAktiven(FREMDER_CODE)).willReturn(Optional.empty());

        mvc.perform(get("/api/zeiterfassung/mein/heute")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/zeiterfassung/mein/heute").header("X-Auth-Token", FREMDER_CODE)
                .with(r -> { r.setRemoteAddr("203.0.113.70"); return r; }))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/zeiterfassung/mein/profil").header("X-Auth-Token", "'; DROP TABLE mitarbeiter; --")
                .with(r -> { r.setRemoteAddr("203.0.113.71"); return r; }))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/zeiterfassung/mein/profil").header("X-Auth-Token", "<script>alert(1)</script>")
                .with(r -> { r.setRemoteAddr("203.0.113.72"); return r; }))
                .andExpect(status().isUnauthorized());
        verify(anzeige, never()).getHeuteGearbeitet(anyString());
    }

    @Test
    void fremderCodeInDerQueryWirdAbgewiesen() throws Exception {
        mvc.perform(get("/api/zeiterfassung/mein/heute").header("X-Auth-Token", CODE).param("token", FREMDER_CODE))
                .andExpect(status().isUnauthorized());
        verify(anzeige, never()).getHeuteGearbeitet(anyString());
    }

    @Test
    void bueroSitzungOhneHandyAnmeldungBekommt403MitMeldung() throws Exception {
        for (String adresse : new String[] { "/api/zeiterfassung/mein/heute", "/api/zeiterfassung/mein/profil",
                "/api/zeiterfassung/mein/langzeitkrankmeldung" }) {
            mvc.perform(get(adresse).with(user("max.mustermann").roles("USER")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Nur in der Handy-App verfügbar."));
        }
        verify(anzeige, never()).getHeuteGearbeitet(anyString());
        verify(mitarbeiterService, never()).findById(any());
    }
}
