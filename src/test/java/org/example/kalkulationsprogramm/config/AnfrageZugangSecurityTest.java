package org.example.kalkulationsprogramm.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.controller.AnfrageZugangController;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageZugangDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.anfragezugang.AnfrageZugangService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

/** {@code /api/anfragen/{id}/zugang} mit den echten Security-Ketten: nur am PC, nie für die Handy-App. */
@WebMvcTest(controllers = AnfrageZugangController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({SecurityConfig.class, MobileUrlaubsantragSecurityTest.FilterBeans.class})
class AnfrageZugangSecurityTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final String FREIGEBEN = "/api/anfragen/5/zugang";
    private static final String ENTZIEHEN = "/api/anfragen/5/zugang/entziehen";
    private static final String BODY = "{\"email\":\"max@example.com\"}";
    private static final AnfrageZugangDto FREI = new AnfrageZugangDto(true, "Demo", null,
            List.of(new AnfrageZugangDto.Zugang("max@example.com", true, LocalDate.of(2027, 1, 27),
                            Instant.parse("2026-12-28T10:05:00Z")),
                    new AnfrageZugangDto.Zugang("erika@example.com", false, null, null)), null);

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private org.example.kalkulationsprogramm.repository.MitarbeiterRepository mitarbeiterRepository;
    @MockitoBean private org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @MockitoBean private AnfrageZugangService service;
    @MockitoBean private AngemeldeterMitarbeiterService angemeldeter;

    private static MockHttpServletRequestBuilder klick(String pfad, String body) {
        return post(pfad).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void ohneAnmeldungGibt401() throws Exception {
        mvc.perform(get(FREIGEBEN)).andExpect(status().isUnauthorized());
        mvc.perform(klick(FREIGEBEN, BODY).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(klick(ENTZIEHEN, BODY).with(csrf())).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void ohneCsrfGibt403() throws Exception {
        mvc.perform(klick(FREIGEBEN, BODY)).andExpect(status().isForbidden());
        mvc.perform(klick(ENTZIEHEN, BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void handyAppHatKeinenZugriff() throws Exception {
        Mitarbeiter mitHandy = new Mitarbeiter();
        mitHandy.setId(7L);
        mitHandy.setAktiv(true);
        when(anmeldeCodes.findeAktiven(TOKEN)).thenReturn(Optional.of(mitHandy));

        mvc.perform(get(FREIGEBEN).header("X-Auth-Token", TOKEN)).andExpect(status().isForbidden());
        mvc.perform(klick(FREIGEBEN, BODY).header("X-Auth-Token", TOKEN)).andExpect(status().isForbidden());
        mvc.perform(klick(ENTZIEHEN, BODY).header("X-Auth-Token", TOKEN)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void standFreigebenUndEntziehenLiefernDenVertrag() throws Exception {
        Mitarbeiter max = new Mitarbeiter();
        given(angemeldeter.bearbeiter(any())).willReturn(max);
        given(service.stand(5L)).willReturn(new AnfrageZugangDto(false, null, null, List.of(), null));
        given(service.freigeben(5L, "max@example.com", max)).willReturn(FREI);
        given(service.entziehen(5L, "max@example.com", max)).willReturn(FREI);

        mvc.perform(get(FREIGEBEN)).andExpect(status().isOk()).andExpect(content().json("""
                {"sichtbar":false,"bezeichnung":null,"stoerung":null,"zugaenge":[],"mailVerschickt":null}
                """, JsonCompareMode.STRICT));
        mvc.perform(klick(FREIGEBEN, BODY).with(csrf())).andExpect(status().isOk()).andExpect(content().json("""
                {"sichtbar":true,"bezeichnung":"Demo","stoerung":null,"mailVerschickt":null,"zugaenge":[
                  {"email":"max@example.com","frei":true,"gueltigBis":"2027-01-27",
                   "mailGeplantUm":"2026-12-28T10:05:00Z"},
                  {"email":"erika@example.com","frei":false,"gueltigBis":null,"mailGeplantUm":null}]}
                """, JsonCompareMode.STRICT));
        mvc.perform(klick(ENTZIEHEN, BODY).with(csrf())).andExpect(status().isOk());
        verify(service).entziehen(5L, "max@example.com", max);
    }

    @Test
    @WithMockUser
    void ohneZugeordnetenMitarbeiterGibt403MitHinweis() throws Exception {
        given(angemeldeter.bearbeiter(any()))
                .willThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, AngemeldeterMitarbeiterService.KEIN_MITARBEITER));

        mvc.perform(klick(FREIGEBEN, BODY).with(csrf())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(AngemeldeterMitarbeiterService.KEIN_MITARBEITER));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"email\":null}", "{\"email\":\"'; DROP TABLE anfrage; --\"}",
            "{\"email\":\"<script>alert(1)</script>\"}"})
    @WithMockUser
    void ungueltigeAdresseGibt400MitMeldung(String body) throws Exception {
        given(service.freigeben(anyLong(), any(), any()))
                .willThrow(new UngueltigeEingabeException("Diese E-Mail-Adresse steht nicht in der Anfrage."));

        mvc.perform(klick(FREIGEBEN, body).with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Diese E-Mail-Adresse steht nicht in der Anfrage."));
    }

    @Test
    @WithMockUser
    void kaputterBodyUndKaputteIdGeben400() throws Exception {
        mvc.perform(klick(FREIGEBEN, "").with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(klick(FREIGEBEN, "{").with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/anfragen/abc/zugang")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "9223372036854775807"})
    @WithMockUser
    void unbekannteAnfrageGibt404(String id) throws Exception {
        given(service.stand(eq(Long.parseLong(id))))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Anfrage nicht gefunden."));

        mvc.perform(get("/api/anfragen/" + id + "/zugang")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Anfrage nicht gefunden."));
    }

    @Test
    @WithMockUser
    void stoerungGibt502MitMeldung() throws Exception {
        given(service.entziehen(anyLong(), anyString(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Hat nicht geklappt."));

        mvc.perform(klick(ENTZIEHEN, BODY).with(csrf())).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value("Hat nicht geklappt."));
    }
}
