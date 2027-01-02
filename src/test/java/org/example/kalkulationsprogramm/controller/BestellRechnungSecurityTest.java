package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.EnumSet;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.RechnungVorgabeDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.ImportRequest;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.BestellRechnungUpload;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** „Rechnung hochladen“ an einer Bestellung: nur angemeldet, mit Rechnungs-Recht, mit CSRF und für sichtbare Bestellungen. */
@WebMvcTest(controllers = BestellRechnungController.class)
@Import({ SecurityConfig.class, BestellRechnungSecurityTest.EchteFilterBeans.class })
class BestellRechnungSecurityTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String VORGABE = "/api/bestellungen-uebersicht/rechnung-vorgabe";
    private static final String HOCHLADEN = "/api/bestellungen-uebersicht/rechnung-hochladen";

    @Autowired private MockMvc mockMvc;
    @MockitoBean private BestellRechnungUpload upload;
    @MockitoBean private LieferantDokumentZugriffService zugriffService;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;

    private final MockMultipartFile pdf = new MockMultipartFile("datei", "rechnung.pdf", "application/pdf",
            "%PDF-1.7".getBytes());

    @BeforeEach
    void allesSichtbar() {
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
        given(zugriffService.istSichtbar(any(), any())).willReturn(true);
    }

    private static MockMultipartFile angaben(String json) {
        return new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes());
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mockMvc.perform(get(VORGABE).param("bestellDokumentId", "12")).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(HOCHLADEN).file(pdf).file(angaben("{}")).param("bestellDokumentId", "12").with(csrf()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(upload);
    }

    @Test
    @WithMockUser
    void ohneDokumentrechte401() throws Exception {
        given(zugriffService.sichtbareTypen(any(), any())).willReturn(Optional.empty());

        mockMvc.perform(get(VORGABE).param("bestellDokumentId", "12")).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(HOCHLADEN).file(pdf).file(angaben("{}")).param("bestellDokumentId", "12").with(csrf()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(upload);
    }

    @Test
    @WithMockUser
    void hochladenOhneCsrf403() throws Exception {
        mockMvc.perform(multipart(HOCHLADEN).file(pdf).file(angaben("{}")).param("bestellDokumentId", "12"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(upload);
    }

    @Test
    @WithMockUser
    void nichtSichtbar404OhneRechnungsRecht403() throws Exception {
        given(zugriffService.istSichtbar(eq(12L), any())).willReturn(false);
        mockMvc.perform(get(VORGABE).param("bestellDokumentId", "12")).andExpect(status().isNotFound());
        mockMvc.perform(multipart(HOCHLADEN).file(pdf).file(angaben("{}")).param("bestellDokumentId", "12").with(csrf()))
                .andExpect(status().isNotFound());

        given(zugriffService.istSichtbar(eq(12L), any())).willReturn(true);
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN)));
        mockMvc.perform(get(VORGABE).param("bestellDokumentId", "12")).andExpect(status().isForbidden());
        mockMvc.perform(multipart(HOCHLADEN).file(pdf).file(angaben("{}")).param("bestellDokumentId", "12").with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(upload);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(strings = { "0", "-5", "", "abc", "'; DROP TABLE lieferant_dokument; --", "<script>alert(1)</script>",
            "99999999999999999999" })
    void ungueltigeBestellung400(String id) throws Exception {
        mockMvc.perform(get(VORGABE).param("bestellDokumentId", id)).andExpect(status().isBadRequest());
        mockMvc.perform(multipart(HOCHLADEN).file(pdf).file(angaben("{}")).param("bestellDokumentId", id).with(csrf()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(upload);
    }

    @Test
    @WithMockUser
    void fehlendeTeile400() throws Exception {
        mockMvc.perform(get(VORGABE)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Die Bestellung fehlt."));
        mockMvc.perform(multipart(HOCHLADEN).file(pdf).param("bestellDokumentId", "12").with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Die Angaben zur Rechnung fehlen."));
        mockMvc.perform(multipart(HOCHLADEN).file(pdf).file(angaben("{kaputt")).param("bestellDokumentId", "12").with(csrf()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(upload);
    }

    @Test
    @WithMockUser
    void vorgabeWieImVertrag() throws Exception {
        given(upload.vorgabe(12L)).willReturn(new RechnungVorgabeDto(4L, "Muster Stahl GmbH", null,
                LieferantDokumentTyp.LIEFERSCHEIN, "B-14"));

        mockMvc.perform(get(VORGABE).param("bestellDokumentId", "12")).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"lieferantId":4,"lieferantName":"Muster Stahl GmbH","bestellDokumentNummer":null,
                         "bestellDokumentTyp":"LIEFERSCHEIN","bestellnummer":"B-14"}"""));
    }

    @Test
    @WithMockUser
    void hochladenReichtDieAngabenWeiter() throws Exception {
        var ref = new DokumentRef();
        ref.id = 77L;
        ref.typ = LieferantDokumentTyp.RECHNUNG;
        given(upload.speichere(eq(12L), any(), any(), any())).willReturn(ref);

        mockMvc.perform(multipart(HOCHLADEN).file(pdf).param("bestellDokumentId", "12").with(csrf()).file(angaben("""
                {"dokumentNummer":"<script>alert(1)</script>","dokumentDatum":"2026-12-01","betragBrutto":191.00}""")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(77))
                .andExpect(jsonPath("$.typ").value("RECHNUNG"));

        var angaben = ArgumentCaptor.forClass(ImportRequest.class);
        verify(upload).speichere(eq(12L), any(), angaben.capture(), any());
        assertThat(angaben.getValue().getBetragBrutto()).isEqualByComparingTo("191.00");
        assertThat(angaben.getValue().getDokumentDatum()).hasToString("2026-12-01");
    }

    @Test
    @WithMockUser
    void fehlerDesDienstesKommenMitMeldungAn() throws Exception {
        given(upload.vorgabe(12L)).willThrow(new NoSuchElementException("No value present"));
        mockMvc.perform(get(VORGABE).param("bestellDokumentId", "12")).andExpect(status().isNotFound());

        given(upload.speichere(any(), any(), any(), any()))
                .willThrow(new UngueltigeEingabeException("Die Rechnungsnummer fehlt."))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Die Rechnung RE-1 gibt es schon."))
                .willThrow(new NoSuchElementException("No value present"));
        int[] erwartet = { 400, 409, 404 };
        for (int code : erwartet) {
            mockMvc.perform(multipart(HOCHLADEN).file(pdf).file(angaben("{}")).param("bestellDokumentId", "12").with(csrf()))
                    .andExpect(status().is(code))
                    .andExpect(jsonPath("$.message").isNotEmpty())
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not("No value present")));
        }
    }
}
