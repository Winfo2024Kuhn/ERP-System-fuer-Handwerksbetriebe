package org.example.kalkulationsprogramm.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.EhegattengehaltDto;
import org.example.kalkulationsprogramm.dto.KasseUebersichtDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.kasse.EhegattengehaltAuszahlung;
import org.example.kalkulationsprogramm.service.kasse.KasseUebersicht;
import org.example.kalkulationsprogramm.service.kasse.KassengeldFehltException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** Kopf der Seite „Kasse“ und Ehegattengehalt: Anmeldung, CSRF, Belegrechte, Antwortform. Nur Dummy-Daten. */
@WebMvcTest(controllers = KasseUebersichtController.class)
@Import({SecurityConfig.class, KasseUebersichtControllerSecurityTest.EchteFilterBeans.class})
class KasseUebersichtControllerSecurityTest {

    private static final String UEBERSICHT = "/api/buchhaltung/kasse/uebersicht";
    private static final String UEBERGABE = "/api/buchhaltung/kasse/ehegattengehalt/uebergabe";
    private static final String UEBERWEISUNG = "/api/buchhaltung/kasse/ehegattengehalt/ueberweisung";
    private static final String DEZEMBER = "{\"monat\":\"2026-12\",\"datum\":\"2026-12-28\"}";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private KasseUebersicht uebersicht;
    @MockitoBean private EhegattengehaltAuszahlung auszahlung;
    @MockitoBean(answers = Answers.CALLS_REAL_METHODS) private BelegZugriff zugriff;
    private Mitarbeiter max;

    @BeforeEach
    void maxMustermann() {
        max = new Mitarbeiter();
        max.setId(7L);
        doReturn(max).when(zugriff).aufrufer(any(), any());
        doReturn(true).when(zugriff).darfSehen(max);
        doReturn(true).when(zugriff).darfScannen(max);
    }

    @Test
    void ohneAnmeldung_401() throws Exception {
        mvc.perform(get(UEBERSICHT)).andExpect(status().isUnauthorized());
        for (String adresse : new String[] {UEBERGABE, UEBERWEISUNG}) {
            mvc.perform(post(adresse).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(DEZEMBER))
                    .andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(uebersicht, auszahlung);
    }

    @Test
    @WithMockUser
    void ohneCsrf_403() throws Exception {
        for (String adresse : new String[] {UEBERGABE, UEBERWEISUNG}) {
            mvc.perform(post(adresse).contentType(MediaType.APPLICATION_JSON).content(DEZEMBER))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(auszahlung);
    }

    @Test
    @WithMockUser
    void ohneBelegrecht_403() throws Exception {
        doReturn(false).when(zugriff).darfSehen(max);
        doReturn(false).when(zugriff).darfScannen(max);

        mvc.perform(get(UEBERSICHT)).andExpect(status().isForbidden());
        for (String adresse : new String[] {UEBERGABE, UEBERWEISUNG}) {
            mvc.perform(post(adresse).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(DEZEMBER))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(uebersicht, auszahlung);
    }

    @Test
    @WithMockUser
    void uebersicht_feldnamenLautVertrag() throws Exception {
        given(uebersicht.lade()).willReturn(new KasseUebersichtDto(new BigDecimal("412.30"), new BigDecimal("50.00"),
                false, new KasseUebersichtDto.Zaehlung(LocalDate.of(2026, 12, 28), new BigDecimal("0.00")),
                new KasseUebersichtDto.BarOffen(3, new BigDecimal("84.20")),
                new KasseUebersichtDto.Ehegattengehalt("2026-12", "Erika Mustermann", new BigDecimal("538.00"),
                        LocalDate.of(2026, 12, 28), "BAR", new BigDecimal("125.70"), null, 0)));

        mvc.perform(get(UEBERSICHT)).andExpect(status().isOk())
                .andExpect(jsonPath("$.bestand").value(412.30))
                .andExpect(jsonPath("$.mindestbestand").value(50.00))
                .andExpect(jsonPath("$.mindestbestandUnterschritten").value(false))
                .andExpect(jsonPath("$.letzteZaehlung.am").value("2026-12-28"))
                .andExpect(jsonPath("$.letzteZaehlung.differenz").value(0.0))
                .andExpect(jsonPath("$.barOffen.anzahl").value(3))
                .andExpect(jsonPath("$.barOffen.summe").value(84.20))
                .andExpect(jsonPath("$.ehegattengehalt.monat").value("2026-12"))
                .andExpect(jsonPath("$.ehegattengehalt.name").value("Erika Mustermann"))
                .andExpect(jsonPath("$.ehegattengehalt.betrag").value(538.00))
                .andExpect(jsonPath("$.ehegattengehalt.faelligAm").value("2026-12-28"))
                .andExpect(jsonPath("$.ehegattengehalt.zahlweg").value("BAR"))
                .andExpect(jsonPath("$.ehegattengehalt.fehlbetrag").value(125.70))
                .andExpect(jsonPath("$.ehegattengehalt.hindernis").value(nullValue()))
                .andExpect(jsonPath("$.ehegattengehalt.weitereOffen").value(0));
    }

    @Test
    @WithMockUser
    void uebergabe_antwortUndFehlendesGeld() throws Exception {
        given(auszahlung.uebergib(any(), eq(max))).willReturn(new EhegattengehaltDto.Uebergeben(
                BelegDto.Response.builder().id(9L).build(), null, new BigDecimal("50.00")));
        mvc.perform(uebergabe(DEZEMBER)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lohnBeleg.id").value(9))
                .andExpect(jsonPath("$.ausgleichBeleg").value(nullValue()))
                .andExpect(jsonPath("$.neuerBestand").value(50.00));

        given(auszahlung.uebergib(any(), eq(max))).willThrow(new KassengeldFehltException(new BigDecimal("125.70")));
        mvc.perform(uebergabe(DEZEMBER)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.fehlbetrag").value(125.70)).andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @WithMockUser
    void schonErledigtOderMonatAbgeschlossen_409MitMeldung() throws Exception {
        given(auszahlung.uebergib(any(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Schon erledigt."));
        mvc.perform(uebergabe(DEZEMBER)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Schon erledigt."));

        org.mockito.Mockito.reset(auszahlung);
        given(auszahlung.uebergib(any(), any())).willThrow(new KassenbuchGesperrtException("Monat zu", "Hinweis"));
        mvc.perform(uebergabe(DEZEMBER)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Monat zu"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"monat\":\"2026-12\",\"datum\":\"'; DROP TABLE beleg; --\"}",
            "{\"monat\":\"2026-12\",\"datum\":\"2026-12-28\",\"fehlbetragQuelle\":\"<script>alert(1)</script>\"}",
            "kein json"})
    @WithMockUser
    void unlesbareAnfrage_400OhneEcho(String inhalt) throws Exception {
        mvc.perform(uebergabe(inhalt)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("script"))));
        verifyNoInteractions(auszahlung);
    }

    @Test
    @WithMockUser
    void ueberweisung_antwortUndUngueltigerMonat() throws Exception {
        given(auszahlung.ueberwiesen(any(), eq(max)))
                .willReturn(new EhegattengehaltDto.Ueberweisung("2026-12", LocalDate.of(2026, 12, 28)));
        mvc.perform(post(UEBERWEISUNG).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(DEZEMBER))
                .andExpect(status().isOk()).andExpect(jsonPath("$.monat").value("2026-12"))
                .andExpect(jsonPath("$.datum").value("2026-12-28"));

        given(auszahlung.ueberwiesen(any(), any())).willThrow(new UngueltigeEingabeException("Wähl den Monat aus."));
        mvc.perform(post(UEBERWEISUNG).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monat\":\"<script>\",\"datum\":\"2026-12-28\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Wähl den Monat aus."));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder uebergabe(String inhalt) {
        return post(UEBERGABE).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(inhalt);
    }
}
