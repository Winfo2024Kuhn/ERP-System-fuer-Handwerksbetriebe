package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.example.kalkulationsprogramm.dto.Mitarbeiter.AnmeldeCodeDto;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeQrCode;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeZugriff;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

@WebMvcTest(MitarbeiterAnmeldeCodeController.class)
@AutoConfigureMockMvc(addFilters = false)
class MitarbeiterAnmeldeCodeControllerTest {

    private static final String CODE = "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b";

    @Autowired
    MockMvc mvc;
    @MockitoBean
    AnmeldeCodes codes;
    @MockitoBean
    AnmeldeCodeQrCode qrCode;
    @MockitoBean
    AnmeldeCodeZugriff zugriff;

    @Test
    void zeigtDenCodeOhneZwischenspeicher() throws Exception {
        given(zugriff.darfSehen(any(), eq(7L))).willReturn(true);
        given(codes.zeige(7L)).willReturn(new AnmeldeCodeDto(true, true, CODE));

        mvc.perform(get("/api/mitarbeiter/7/anmelde-code"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.vorhanden").value(true))
                .andExpect(jsonPath("$.anzeigbar").value(true))
                .andExpect(jsonPath("$.code").value(CODE));
    }

    @Test
    void nichtAnzeigbarerCodeKommtOhneCode() throws Exception {
        given(zugriff.darfSehen(any(), eq(7L))).willReturn(true);
        given(codes.zeige(7L)).willReturn(AnmeldeCodeDto.nichtAnzeigbar());

        mvc.perform(get("/api/mitarbeiter/7/anmelde-code"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vorhanden").value(true))
                .andExpect(jsonPath("$.anzeigbar").value(false))
                .andExpect(jsonPath("$.code").doesNotExist());
    }

    @Test
    void neuerCodeWirdErzeugt() throws Exception {
        given(zugriff.darfSehen(any(), eq(7L))).willReturn(true);
        given(codes.erneuere(eq(7L), any())).willReturn(new AnmeldeCodeDto(true, false, CODE));

        mvc.perform(post("/api/mitarbeiter/7/anmelde-code"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.vorhanden").value(true))
                .andExpect(jsonPath("$.anzeigbar").value(false))
                .andExpect(jsonPath("$.code").value(CODE));
    }

    @Test
    void fremderMitarbeiterBekommt403MitMeldung() throws Exception {
        given(zugriff.darfSehen(any(), anyLong())).willReturn(false);

        mvc.perform(get("/api/mitarbeiter/8/anmelde-code"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(post("/api/mitarbeiter/8/anmelde-code"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(get("/api/mitarbeiter/8/qr-code")).andExpect(status().isForbidden());
        verify(codes, never()).zeige(anyLong());
        verify(codes, never()).erneuere(anyLong(), any());
        verify(qrCode, never()).png(anyLong(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void unbekannteOderSystemIdGibt404() throws Exception {
        given(zugriff.darfSehen(any(), anyLong())).willReturn(true);
        for (long id : new long[] { 0L, -1L, Long.MAX_VALUE, 1L }) {
            var nichtGefunden = new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden.");
            willThrow(nichtGefunden).given(codes).zeige(id);
            willThrow(nichtGefunden).given(codes).erneuere(eq(id), any());
            mvc.perform(get("/api/mitarbeiter/" + id + "/anmelde-code"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Mitarbeiter nicht gefunden."));
            mvc.perform(post("/api/mitarbeiter/" + id + "/anmelde-code")).andExpect(status().isNotFound());
        }
    }

    @Test
    void ungueltigeIdGibt400() throws Exception {
        for (String id : new String[] { "abc", "'; DROP TABLE mitarbeiter; --", "<img src=x onerror=alert(1)>" }) {
            mvc.perform(get("/api/mitarbeiter/{id}/anmelde-code", id)).andExpect(status().isBadRequest());
        }
        verify(codes, never()).zeige(anyLong());
    }

    @Test
    void qrCodeIstEinPngOhneZwischenspeicher() throws Exception {
        given(zugriff.darfSehen(any(), eq(7L))).willReturn(true);
        given(qrCode.png(7L, 250, 250)).willReturn(Optional.of(new byte[] { 1, 2, 3 }));

        mvc.perform(get("/api/mitarbeiter/7/qr-code").param("width", "250").param("height", "250"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(new byte[] { 1, 2, 3 }));
    }

    @Test
    void qrCodeOhneAnzeigbarenCodeGibt404() throws Exception {
        given(zugriff.darfSehen(any(), eq(7L))).willReturn(true);
        given(qrCode.png(7L, 300, 300)).willReturn(Optional.empty());

        mvc.perform(get("/api/mitarbeiter/7/qr-code")).andExpect(status().isNotFound());
    }

    @Test
    void alteRegenerateAdresseGibtEsNichtMehr() throws Exception {
        given(zugriff.darfSehen(any(), anyLong())).willReturn(true);

        mvc.perform(post("/api/mitarbeiter/7/regenerate-token")).andExpect(status().is4xxClientError());
        verify(codes, never()).erneuere(anyLong(), any());
    }
}
