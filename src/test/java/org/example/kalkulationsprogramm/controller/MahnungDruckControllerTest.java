package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.dto.mahnwesen.MahnungDruckDto;
import org.example.kalkulationsprogramm.service.AutoMahnVersandService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.finanzen.FinanzenSichtbarkeitService;
import org.example.kalkulationsprogramm.service.mahnwesen.MahnungDruckService;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/** Mahnung drucken über die echte {@link SecurityConfig}: Anmeldung, CSRF, Finanzen-Sperre, Fehlermeldungen. */
@WebMvcTest(MahnwesenController.class)
@Import({ SecurityConfig.class, MahnungDruckControllerTest.Beans.class })
@MockitoBean(types = { AutoMahnVersandService.class, AnmeldeCodes.class })
class MahnungDruckControllerTest
{
    @TestConfiguration
    static class Beans
    {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter()
        {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String VORBEREITEN = "/api/mahnwesen/mahnungen/5/druck-vorbereiten";
    private static final String GEDRUCKT = "/api/mahnwesen/mahnungen/5/gedruckt";
    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 28);

    @Autowired MockMvc mvc;
    @MockitoBean MahnungDruckService druck;
    @MockitoBean FinanzenSichtbarkeitService finanzen;
    @MockitoBean FrontendUserDetailsService frontendUserDetailsService;

    @BeforeEach
    void setUp()
    {
        SitzungsRechteImTest.rechteUnveraendert(frontendUserDetailsService);
        given(finanzen.darfFinanzenSehen(any())).willReturn(true);
    }

    private static RequestPostProcessor buero()
    {
        return user(new FrontendUserPrincipal(1L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.USER)));
    }

    @Test
    void bueroNutzerBereitetDruckVorUndMerktIhn() throws Exception
    {
        given(druck.druckVorbereiten(5L)).willReturn(
                new MahnungDruckDto(5L, "/api/dokumente/neu.pdf", HEUTE, HEUTE.plusDays(7), null));
        given(druck.alsGedrucktMerken(5L)).willReturn(
                new MahnungDruckDto(5L, "/api/dokumente/neu.pdf", HEUTE, HEUTE.plusDays(7), HEUTE));

        mvc.perform(post(VORBEREITEN).with(buero()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.url").value("/api/dokumente/neu.pdf"))
                .andExpect(jsonPath("$.rechnungsdatum").value("2026-12-28"))
                .andExpect(jsonPath("$.faelligkeitsdatum").value("2027-01-04"))
                .andExpect(jsonPath("$.gedrucktAm").value((Object) null));
        mvc.perform(post(GEDRUCKT).with(buero()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gedrucktAm").value("2026-12-28"));
    }

    @ParameterizedTest
    @ValueSource(strings = { VORBEREITEN, GEDRUCKT })
    void ohneAnmeldung401OhneCsrfUndOhneFinanzen403(String pfad) throws Exception
    {
        mvc.perform(post(pfad).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post(pfad).with(buero())).andExpect(status().isForbidden());
        given(finanzen.darfFinanzenSehen(any())).willReturn(false);
        mvc.perform(post(pfad).with(buero()).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(druck);
    }

    @Test
    void fehlerKommenAlsMessage() throws Exception
    {
        given(druck.druckVorbereiten(5L))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Mahnung nicht gefunden."));
        given(druck.alsGedrucktMerken(5L)).willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Diese Mahnung wurde per E-Mail verschickt und muss nicht gedruckt werden."));

        mvc.perform(post(VORBEREITEN).with(buero()).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Mahnung nicht gefunden."));
        mvc.perform(post(GEDRUCKT).with(buero()).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Diese Mahnung wurde per E-Mail verschickt und muss nicht gedruckt werden."));
    }

    @ParameterizedTest
    @ValueSource(strings = { "abc", "1' OR '1'='1", "9223372036854775808", "<img src=x>" })
    void ungueltigeId400(String id) throws Exception
    {
        mvc.perform(post("/api/mahnwesen/mahnungen/{id}/druck-vorbereiten", id).with(buero()).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/mahnwesen/mahnungen/{id}/gedruckt", id).with(buero()).with(csrf()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(druck);
    }

    /** Der Mahnlauf bleibt Sache der Admins. */
    @Test
    void laufBleibtAdmins() throws Exception
    {
        mvc.perform(post("/api/mahnwesen/lauf").with(buero()).with(csrf())).andExpect(status().isForbidden());
    }
}
