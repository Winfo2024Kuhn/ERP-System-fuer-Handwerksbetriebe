package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.FassungKandidaten;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.fassung.FassungKandidatenService;
import org.example.kalkulationsprogramm.service.fassung.FassungService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** Rechte, Eingabeprüfung und Fehlermeldungen der Endpunkte für geänderte Auftragsbestätigungen. */
@WebMvcTest(controllers = FassungController.class)
@Import({ SecurityConfig.class, FassungControllerSecurityTest.EchteFilterBeans.class })
class FassungControllerSecurityTest {

    private static final String BASIS = "/api/bestellungen-uebersicht";
    private static final String GUELTIG = "{\"neuDokumentId\":2,\"altDokumentId\":1,\"entscheidung\":\"NEUE_VERSION\"}";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private LieferantDokumentZugriffService zugriffService;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private FrontendUserProfileRepository frontendUserProfileRepository;
    @MockitoBean private FassungService fassungService;
    @MockitoBean private FassungKandidatenService kandidatenService;

    @BeforeEach
    void allesSichtbar() {
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
        given(zugriffService.istSichtbar(anyLong(), any())).willReturn(true);
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mockMvc.perform(post(BASIS + "/fassung").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(BASIS + "/fassung/1").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASIS + "/fassung-kandidaten/1")).andExpect(status().isUnauthorized());
        verifyNoInteractions(fassungService, kandidatenService);
    }

    @Test
    @WithMockUser
    void ohneDokumentrechte401() throws Exception {
        given(zugriffService.sichtbareTypen(any(), any())).willReturn(Optional.empty());

        mockMvc.perform(post(BASIS + "/fassung").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(BASIS + "/fassung/1").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASIS + "/fassung-kandidaten/1")).andExpect(status().isUnauthorized());
        verifyNoInteractions(fassungService, kandidatenService);
    }

    @Test
    @WithMockUser
    void ohneCsrfToken403() throws Exception {
        mockMvc.perform(post(BASIS + "/fassung").contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(BASIS + "/fassung/1")).andExpect(status().isForbidden());
        verifyNoInteractions(fassungService);
    }

    /** Fehlt oder ist nicht sichtbar: dieselbe Antwort, sonst ließe sich erraten, welche Belege es gibt. */
    @Test
    @WithMockUser
    void nichtSichtbar404() throws Exception {
        given(zugriffService.istSichtbar(eq(1L), any())).willReturn(false);

        mockMvc.perform(post(BASIS + "/fassung").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isNotEmpty());
        mockMvc.perform(delete(BASIS + "/fassung/1").with(csrf())).andExpect(status().isNotFound());
        mockMvc.perform(get(BASIS + "/fassung-kandidaten/1")).andExpect(status().isNotFound());
        verifyNoInteractions(fassungService, kandidatenService);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = {
            "{}",
            "{\"neuDokumentId\":2,\"altDokumentId\":1}",
            "{\"neuDokumentId\":0,\"altDokumentId\":1,\"entscheidung\":\"NEUE_VERSION\"}",
            "{\"neuDokumentId\":2,\"altDokumentId\":-1,\"entscheidung\":\"BEIDE_GELTEN\"}",
            "{\"neuDokumentId\":\"1; DROP TABLE x\",\"altDokumentId\":1,\"entscheidung\":\"NEUE_VERSION\"}",
            "{\"neuDokumentId\":2,\"altDokumentId\":1,\"entscheidung\":\"<script>alert(1)</script>\"}" })
    void ungueltigerBody400(String body) throws Exception {
        mockMvc.perform(post(BASIS + "/fassung").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(content().string(not(containsString("script"))));
        verifyNoInteractions(fassungService);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = { "0", "-1", "abc", "1' OR '1'='1" })
    void ungueltigeId400(String id) throws Exception {
        mockMvc.perform(delete(BASIS + "/fassung/{id}", id).with(csrf())).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASIS + "/fassung-kandidaten/{id}", id)).andExpect(status().isBadRequest());
        verifyNoInteractions(fassungService, kandidatenService);
    }

    @Test
    @WithMockUser
    void entscheidungKommtAn() throws Exception {
        mockMvc.perform(post(BASIS + "/fassung").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        verify(fassungService).entscheide(eq(2L), eq(1L), eq(ErsetzungsEntscheidung.NEUE_VERSION), any());

        mockMvc.perform(delete(BASIS + "/fassung/1").with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(fassungService).macheRueckgaengig(eq(1L), any());
    }

    @Test
    @WithMockUser
    void schonErsetzt409MitMeldung() throws Exception {
        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Schon ersetzt."))
                .when(fassungService).entscheide(any(), any(), any(), any());

        mockMvc.perform(post(BASIS + "/fassung").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(GUELTIG))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("Schon ersetzt."));
    }

    @Test
    @WithMockUser
    void kandidatenHoechstens50JeSeite() throws Exception {
        given(kandidatenService.suche(any(), any(), any())).willReturn(new FassungKandidaten(List.of(), 0, 0, 20));

        mockMvc.perform(get(BASIS + "/fassung-kandidaten/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eintraege").isArray()).andExpect(jsonPath("$.gesamt").value(0))
                .andExpect(jsonPath("$.seite").value(0)).andExpect(jsonPath("$.groesse").value(20));
        mockMvc.perform(get(BASIS + "/fassung-kandidaten/1").param("groesse", "100000").param("seite", "-3"))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> seiten = ArgumentCaptor.forClass(Pageable.class);
        verify(kandidatenService, org.mockito.Mockito.times(2)).suche(eq(1L), isNull(), seiten.capture());
        assertThat(seiten.getAllValues()).extracting(Pageable::getPageSize).containsExactly(20, 50);
        assertThat(seiten.getAllValues()).extracting(Pageable::getPageNumber).containsOnly(0);
    }

    @Test
    @WithMockUser
    void sucheKommtAlsWertAnUndIstBegrenzt() throws Exception {
        mockMvc.perform(get(BASIS + "/fassung-kandidaten/1").param("suche", "'; DROP TABLE x; --"))
                .andExpect(status().isOk());
        verify(kandidatenService).suche(eq(1L), eq("'; DROP TABLE x; --"), any());

        mockMvc.perform(get(BASIS + "/fassung-kandidaten/1").param("suche", "x".repeat(201)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
    }
}
