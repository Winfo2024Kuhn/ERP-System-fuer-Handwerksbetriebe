package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.dto.Projekt.KundenzahlungRequest;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektDokumentResponseDto;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.finanzen.FinanzenSichtbarkeitService;
import org.example.kalkulationsprogramm.service.kundenzahlung.KundenzahlungService;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

/** Bezahlt-Haken der offenen Posten: Vertrag, Anmeldung, CSRF, Recht „Finanzen“ und unsaubere Eingaben. */
@WebMvcTest(controllers = KundenzahlungController.class)
@Import({ SecurityConfig.class, KundenzahlungControllerTest.EchteFilterBeans.class })
class KundenzahlungControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String ZAHLUNG =
            "{\"bezahlt\":true,\"bezahltAm\":\"2027-01-11\",\"gezahltBrutto\":1166.20,\"restErlassen\":false}";

    @Autowired private MockMvc mockMvc;
    @MockitoBean private KundenzahlungService zahlungen;
    @MockitoBean private AusgangsDokumentAnfrageHilfe anfrageHilfe;
    @MockitoBean private FinanzenSichtbarkeitService finanzen;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private MitarbeiterRepository mitarbeiterRepository;

    @BeforeEach
    void darfFinanzenSehen() {
        given(finanzen.darfFinanzenSehen(any())).willReturn(true);
        given(frontendUserDetailsService.aktuellerStand(any())).willAnswer(a -> Optional.of(a.getArgument(0)));
        given(anfrageHilfe.clientIp(any())).willReturn("127.0.0.1");
    }

    private static MockHttpServletRequestBuilder anfrage(Object id, String json) {
        return put("/api/projekte/dokumente/" + id + "/bezahlt").contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private ResultActions alsMax(Object id, String json) throws Exception {
        return mockMvc.perform(anfrage(id, json).with(csrf()).with(user(new FrontendUserPrincipal(42L,
                "max@example.com", "Max Mustermann", "", true, Set.of(FrontendUserRole.USER)))));
    }

    @Test
    void speichertDieZahlungUndLiefertDenPosten() throws Exception {
        ProjektDokumentResponseDto posten = new ProjektDokumentResponseDto();
        posten.setId(7L);
        posten.setBezahlt(true);
        posten.setBezahltAm(LocalDate.of(2027, 1, 11));
        posten.setGezahltBrutto(new BigDecimal("1166.20"));
        posten.setAbzugBrutto(new BigDecimal("23.80"));
        posten.setAbzugArt(KundenabzugArt.SKONTO);
        given(zahlungen.setze(any(), any(), any(), any())).willReturn(posten);

        alsMax(7, ZAHLUNG).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.bezahltAm").value("2027-01-11"))
                .andExpect(jsonPath("$.gezahltBrutto").value(1166.20))
                .andExpect(jsonPath("$.abzugBrutto").value(23.80))
                .andExpect(jsonPath("$.abzugArt").value("SKONTO"));

        verify(zahlungen).setze(7L, new KundenzahlungRequest(true, LocalDate.of(2027, 1, 11),
                new BigDecimal("1166.20"), false), 42L, "127.0.0.1");
    }

    @Test
    void zuruecknehmenBrauchtNurDenHaken() throws Exception {
        alsMax(7, "{\"bezahlt\":false}").andExpect(status().isOk());

        verify(zahlungen).setze(7L, new KundenzahlungRequest(false, null, null, false), 42L, "127.0.0.1");
    }

    @Test
    void meldungenDesServiceKommenAlsMessage() throws Exception {
        given(zahlungen.setze(eq(7L), any(), any(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Es fehlen noch 23,80 €."));
        given(zahlungen.setze(eq(Long.MAX_VALUE), any(), any(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Rechnung gibt es nicht mehr."));

        alsMax(7, ZAHLUNG).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Es fehlen noch 23,80 €."));
        alsMax(Long.MAX_VALUE, ZAHLUNG).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Diese Rechnung gibt es nicht mehr."));
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1", "abc", "99999999999999999999" })
    void ungueltigeIdGibt400(String id) throws Exception {
        alsMax(id, ZAHLUNG).andExpect(status().isBadRequest());
        verifyNoInteractions(zahlungen);
    }

    @ParameterizedTest
    @ValueSource(strings = { "{\"bezahlt\":true,\"bezahltAm\":\"<script>alert(1)</script>\"}",
            "{\"bezahlt\":true,\"gezahltBrutto\":\"1; DROP TABLE projekt_dokument;--\"}", "{kaputt", "" })
    void unlesbaresGibt400OhneDenInhaltZuWiederholen(String json) throws Exception {
        alsMax(7, json).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Datum oder Betrag stimmen nicht. Prüf die Angaben."))
                .andExpect(content().string(Matchers.not(Matchers.containsString("script"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("DROP"))));
        verifyNoInteractions(zahlungen);
    }

    @Test
    void ohneHakenGibt400() throws Exception {
        alsMax(7, "{}").andExpect(status().isBadRequest());
        verifyNoInteractions(zahlungen);
    }

    @Test
    void ohneAnmeldung401UndOhneCsrf403() throws Exception {
        mockMvc.perform(anfrage(7, ZAHLUNG).with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(anfrage(7, ZAHLUNG).with(user("max@example.com").roles("USER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(zahlungen);
    }

    @Test
    void ohneRechtFinanzen403() throws Exception {
        given(finanzen.darfFinanzenSehen(any())).willReturn(false);

        alsMax(7, ZAHLUNG).andExpect(status().isForbidden());
        verifyNoInteractions(zahlungen);
    }

    /** Der frühere Haken ohne Datum und Betrag darf nicht weiterleben. */
    @Test
    void altesPatchGibtEsNichtMehr() throws Exception {
        mockMvc.perform(patch("/api/projekte/dokumente/7/bezahlt").param("bezahlt", "true").with(csrf())
                .with(user("max@example.com").roles("USER"))).andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(zahlungen);
    }
}
