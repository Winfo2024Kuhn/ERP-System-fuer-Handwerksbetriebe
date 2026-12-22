package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.dto.offeneposten.SammelueberweisungVorschauDto;
import org.example.kalkulationsprogramm.service.offeneposten.EingangsrechnungBezahlung;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.example.kalkulationsprogramm.service.sammelueberweisung.SammelueberweisungService;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/**
 * Sammelüberweisung über die echte {@link SecurityConfig}: Anmeldung, CSRF, Recht (403 mit Satz),
 * 400-Meldungen, Datei-Kopfzeilen und kaputte Eingaben.
 */
@WebMvcTest(SammelueberweisungController.class)
@Import({ SecurityConfig.class, SammelueberweisungControllerTest.EchteFilterBeans.class })
class SammelueberweisungControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String BASIS = "/api/offene-posten/eingang";
    private static final String VORSCHAU = "{\"ids\":[1,2],\"ausfuehrungsdatum\":\"2026-12-22\"}";

    @Autowired MockMvc mvc;

    @MockitoBean SammelueberweisungService service;
    @MockitoBean EingangsrechnungBezahlung bezahlung;
    @MockitoBean org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean FrontendUserDetailsService frontendUserDetailsService;

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(frontendUserDetailsService);
    }

    private static RequestPostProcessor buero() {
        return user(new FrontendUserPrincipal(1L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.USER)));
    }

    @Test
    void ohneAnmeldungNichtErlaubt() throws Exception {
        mvc.perform(post(BASIS + "/sammelueberweisung/vorschau").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(VORSCHAU))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void ohneCsrfVerboten() throws Exception {
        mvc.perform(post(BASIS + "/sammelueberweisung/vorschau").with(buero())
                .contentType(MediaType.APPLICATION_JSON).content(VORSCHAU))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void vorschauLiefertPostenUndSumme() throws Exception {
        var posten = new SammelueberweisungVorschauDto.Posten(7L, "Muster GmbH", "RE-123", new BigDecimal("1166.20"),
                true, "DE02120300000000202051", "Muster GmbH", "RE-123 Kd-Nr 4711", null, new BigDecimal("1190.00"),
                new BigDecimal("1166.20"), new BigDecimal("2"), null);
        given(service.vorschau(any(), any(), any())).willReturn(new SammelueberweisungVorschauDto(List.of(posten), 1,
                new BigDecimal("1166.20"), "Max Mustermann Metallbau", "DE89370400440532013000", null));

        mvc.perform(post(BASIS + "/sammelueberweisung/vorschau").with(buero()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(VORSCHAU))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anzahl").value(1))
                .andExpect(jsonPath("$.summe").value(1166.20))
                .andExpect(jsonPath("$.posten[0].mitSkonto").value(true))
                .andExpect(jsonPath("$.posten[0].sperrgrund").doesNotExist())
                .andExpect(jsonPath("$.auftraggeberFehler").doesNotExist());
    }

    @Test
    void ohneRecht403MitSatz() throws Exception {
        given(service.vorschau(any(), any(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, RechnungsGenehmigungRecht.KEIN_LESERECHT));

        mvc.perform(post(BASIS + "/sammelueberweisung/vorschau").with(buero()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(VORSCHAU))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(RechnungsGenehmigungRecht.KEIN_LESERECHT));
    }

    @Test
    void dateiAlsXmlMitDateiname() throws Exception {
        byte[] xml = "<Document/>".getBytes(StandardCharsets.UTF_8);
        given(service.datei(any(), any(), any()))
                .willReturn(new SammelueberweisungService.Datei(xml, "Sammelueberweisung_2026-12-22.xml"));

        mvc.perform(post(BASIS + "/sammelueberweisung").with(buero()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ausfuehrungsdatum\":\"2026-12-22\",\"posten\":[{\"id\":1,\"betrag\":10.5}]}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"Sammelueberweisung_2026-12-22.xml\""))
                .andExpect(content().bytes(xml));
    }

    @Test
    void fehlerDesDienstesAls400MitSatz() throws Exception {
        given(service.datei(any(), any(), any())).willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                SammelueberweisungService.NICHTS_UEBERWEISBAR));

        mvc.perform(post(BASIS + "/sammelueberweisung").with(buero()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ausfuehrungsdatum\":\"2026-12-22\",\"posten\":[{\"id\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(SammelueberweisungService.NICHTS_UEBERWEISBAR));
    }

    @Test
    void kaputteEingabenGeben400() throws Exception {
        for (String body : new String[] { "{\"ids\":[\"1; DROP TABLE lieferant_geschaeftsdokument\"]}",
                "{\"ids\":[1],\"ausfuehrungsdatum\":\"<script>alert(1)</script>\"}",
                "{\"ids\":[99999999999999999999999]}", "kein json" }) {
            mvc.perform(post(BASIS + "/sammelueberweisung/vorschau").with(buero()).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @Test
    void sammelBezahltGibtAnzahlUndUebersprungene() throws Exception {
        given(bezahlung.bezahltSammel(any(), any(), any()))
                .willReturn(new org.example.kalkulationsprogramm.dto.offeneposten.SammelBezahltErgebnis(2, 1));

        mvc.perform(post(BASIS + "/bezahlt-sammel").with(buero()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"bezahltAm\":\"2026-12-20\",\"posten\":[{\"id\":1,\"gezahltBrutto\":10},"
                        + "{\"id\":2,\"gezahltBrutto\":20}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anzahl").value(2))
                .andExpect(jsonPath("$.uebersprungen").value(1));
    }

    @Test
    void sammelBezahltOhneCsrfVerboten() throws Exception {
        mvc.perform(post(BASIS + "/bezahlt-sammel").with(buero())
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(bezahlung);
    }
}
