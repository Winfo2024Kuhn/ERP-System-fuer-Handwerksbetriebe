package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.LohnabrechnungService;
import org.example.kalkulationsprogramm.service.lohn.KeinLohnVermerk;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungBearbeiten;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungFassungen;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungNachtrag;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungVorschlag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lohn nachtragen und „Kein Lohn“ vermerken: Statuscodes und Meldungen. Rechte prüft
 * {@link LohnabrechnungSecurityTest}. Dummy-Daten: Max Mustermann.
 */
@WebMvcTest(LohnabrechnungController.class)
@AutoConfigureMockMvc(addFilters = false)
class LohnabrechnungNachtragControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private LohnabrechnungService service;
    @MockitoBean private LohnabrechnungNachtrag nachtrag;
    @MockitoBean private KeinLohnVermerk keinLohn;
    @MockitoBean private LohnZugriff lohnZugriff;
    @MockitoBean private LohnabrechnungBearbeiten bearbeiten;
    @MockitoBean private LohnabrechnungVorschlag vorschlag;
    @MockitoBean private LohnabrechnungFassungen fassungen;

    private static LohnabrechnungDto dto() {
        LohnabrechnungDto dto = new LohnabrechnungDto();
        dto.setId(42L);
        dto.setMitarbeiterId(3L);
        dto.setMitarbeiterName("Max Mustermann");
        dto.setJahr(2026);
        dto.setMonat(3);
        dto.setBruttolohn(new BigDecimal("3100.50"));
        dto.setStatus("VON_HAND");
        return dto;
    }

    @Test
    void nachtragenOhneDatei201() throws Exception {
        when(nachtrag.nachtragen(eq(3L), eq(2026), eq(3), any(), isNull(), isNull())).thenReturn(dto());

        mvc.perform(multipart("/api/lohnabrechnungen").param("mitarbeiterId", "3").param("jahr", "2026")
                        .param("monat", "3").param("bruttolohn", "3100.50"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/lohnabrechnungen/42"))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.hatPdf").value(false))
                .andExpect(jsonPath("$.status").value("VON_HAND"));
        verify(nachtrag).nachtragen(eq(3L), eq(2026), eq(3),
                argThat(b -> b.compareTo(new BigDecimal("3100.50")) == 0), isNull(), isNull());
    }

    @Test
    void nachtragenMitDatei201() throws Exception {
        MockMultipartFile pdf = new MockMultipartFile("datei", "lohn.pdf", "application/pdf", "%PDF-1.7".getBytes());
        LohnabrechnungDto mitPdf = dto();
        mitPdf.setHatPdf(true);
        mitPdf.setDownloadUrl("/api/lohnabrechnungen/42/download");
        when(nachtrag.nachtragen(eq(3L), eq(2026), eq(3), any(), any(), any())).thenReturn(mitPdf);

        mvc.perform(multipart("/api/lohnabrechnungen").file(pdf).param("mitarbeiterId", "3")
                        .param("jahr", "2026").param("monat", "3").param("bruttolohn", "3100.50")
                        .param("seiten", "3-4"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hatPdf").value(true))
                .andExpect(jsonPath("$.downloadUrl").value("/api/lohnabrechnungen/42/download"));
        verify(nachtrag).nachtragen(eq(3L), eq(2026), eq(3), any(),
                argThat(d -> d != null && "lohn.pdf".equals(d.getOriginalFilename())), eq("3-4"));
    }

    @Test
    void fachlicheFehlerKommenAlsMessage() throws Exception {
        when(nachtrag.nachtragen(any(), any(), any(), any(), any(), any()))
                .thenThrow(new UngueltigeEingabeException("Der Monat liegt in der Zukunft."))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                        "Für Max Mustermann gibt es im März 2026 schon eine Lohnabrechnung."))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden."));

        mvc.perform(multipart("/api/lohnabrechnungen").param("mitarbeiterId", "3").param("jahr", "2026")
                        .param("monat", "12").param("bruttolohn", "3000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Der Monat liegt in der Zukunft."));
        mvc.perform(multipart("/api/lohnabrechnungen").param("mitarbeiterId", "3").param("jahr", "2026")
                        .param("monat", "3").param("bruttolohn", "3000"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Für Max Mustermann gibt es im März 2026 schon eine Lohnabrechnung."));
        mvc.perform(multipart("/api/lohnabrechnungen").param("mitarbeiterId", "99").param("jahr", "2026")
                        .param("monat", "3").param("bruttolohn", "3000"))
                .andExpect(status().isNotFound());
    }

    @Test
    void fehlendeFelderGehenAnDenServiceFuerDeutscheMeldung() throws Exception {
        when(nachtrag.nachtragen(any(), any(), any(), isNull(), any(), any()))
                .thenThrow(new UngueltigeEingabeException("Bitte einen Bruttolohn größer als 0 eintragen."));

        mvc.perform(multipart("/api/lohnabrechnungen").param("mitarbeiterId", "3").param("jahr", "2026")
                        .param("monat", "3"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte einen Bruttolohn größer als 0 eintragen."));
    }

    @Test
    void ungueltigeIdsSqlInjectionUndXssGeben400() throws Exception {
        mvc.perform(multipart("/api/lohnabrechnungen").param("mitarbeiterId", "'; DROP TABLE lohnabrechnung; --")
                        .param("jahr", "2026").param("monat", "3").param("bruttolohn", "3000"))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/lohnabrechnungen").param("mitarbeiterId", "3").param("jahr", "2026")
                        .param("monat", "3").param("bruttolohn", "<script>alert(1)</script>"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/lohnabrechnungen/kein-lohn").param("mitarbeiterId", "abc")
                        .param("jahr", "2026").param("monat", "3"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/lohnabrechnungen/kein-lohn").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mitarbeiterId\":\"<script>\",\"jahr\":2026,\"monat\":3}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(nachtrag, keinLohn);
    }

    @Test
    void keinLohnSetzenUndEntfernen204() throws Exception {
        mvc.perform(put("/api/lohnabrechnungen/kein-lohn").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mitarbeiterId\":3,\"jahr\":2026,\"monat\":4}"))
                .andExpect(status().isNoContent());
        verify(keinLohn).setzen(3L, 2026, 4);

        mvc.perform(delete("/api/lohnabrechnungen/kein-lohn").param("mitarbeiterId", "3")
                        .param("jahr", "2026").param("monat", "4"))
                .andExpect(status().isNoContent());
        verify(keinLohn).entfernen(3L, 2026, 4);
    }

    @Test
    void keinLohnFehler() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden."))
                .when(keinLohn).setzen(99L, 2026, 4);
        doThrow(new UngueltigeEingabeException("Bitte einen Monat von 1 bis 12 wählen."))
                .when(keinLohn).setzen(3L, 2026, 13);

        mvc.perform(put("/api/lohnabrechnungen/kein-lohn").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mitarbeiterId\":99,\"jahr\":2026,\"monat\":4}"))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/lohnabrechnungen/kein-lohn").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mitarbeiterId\":3,\"jahr\":2026,\"monat\":13}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte einen Monat von 1 bis 12 wählen."));
    }

    @Test
    void downloadOhnePdf404() throws Exception {
        when(service.findPdf(42L)).thenReturn(java.util.Optional.empty());

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/lohnabrechnungen/42/download"))
                .andExpect(status().isNotFound());
    }
}
