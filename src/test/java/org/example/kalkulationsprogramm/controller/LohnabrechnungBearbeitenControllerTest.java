package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.dto.LohnabrechnungFassungDto;
import org.example.kalkulationsprogramm.dto.LohnabrechnungVorschlagDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.LohnabrechnungService;
import org.example.kalkulationsprogramm.service.LohnabrechnungService.PdfDatei;
import org.example.kalkulationsprogramm.service.lohn.KeinLohnVermerk;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungBearbeiten;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungFassungen;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungNachtrag;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungVorschlag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lohnabrechnung bearbeiten und KI-Vorschlag: Statuscodes, Felder und Meldungen. Rechte prüft
 * {@link LohnabrechnungSecurityTest}. Dummy-Daten: Max Mustermann.
 */
@WebMvcTest(LohnabrechnungController.class)
@AutoConfigureMockMvc(addFilters = false)
class LohnabrechnungBearbeitenControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private LohnabrechnungService service;
    @MockitoBean private LohnabrechnungNachtrag nachtrag;
    @MockitoBean private LohnabrechnungBearbeiten bearbeiten;
    @MockitoBean private LohnabrechnungVorschlag vorschlag;
    @MockitoBean private LohnabrechnungFassungen fassungen;
    @MockitoBean private KeinLohnVermerk keinLohn;
    @MockitoBean private LohnZugriff lohnZugriff;

    private static final MockMultipartFile PDF =
            new MockMultipartFile("datei", "Sammel November.pdf", "application/pdf", "%PDF-1.7".getBytes());

    private static LohnabrechnungDto dto() {
        LohnabrechnungDto dto = new LohnabrechnungDto();
        dto.setId(42L);
        dto.setMitarbeiterId(3L);
        dto.setMitarbeiterName("Max Mustermann");
        dto.setJahr(2026);
        dto.setMonat(11);
        dto.setBruttolohn(new BigDecimal("2879.80"));
        dto.setStatus("ANALYSIERT");
        dto.setHatPdf(true);
        return dto;
    }

    // ==================== PUT /{id} ====================

    @Test
    void bearbeitenNurBruttolohn200() throws Exception {
        when(bearbeiten.bearbeiten(eq(42L), any(), isNull(), isNull(), any())).thenReturn(dto());

        mvc.perform(multipart(HttpMethod.PUT, "/api/lohnabrechnungen/42").param("bruttolohn", "2879.80"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.bruttolohn").value(2879.80))
                .andExpect(jsonPath("$.status").value("ANALYSIERT"));
        verify(bearbeiten).bearbeiten(eq(42L), argThat(b -> b.compareTo(new BigDecimal("2879.80")) == 0),
                isNull(), isNull(), any());
    }

    @Test
    void bearbeitenMitDateiUndSeiten() throws Exception {
        when(bearbeiten.bearbeiten(eq(42L), any(), any(), any(), any())).thenReturn(dto());

        mvc.perform(multipart(HttpMethod.PUT, "/api/lohnabrechnungen/42").file(PDF)
                        .param("bruttolohn", "2879.80").param("seiten", "3-4"))
                .andExpect(status().isOk());
        verify(bearbeiten).bearbeiten(eq(42L), any(),
                argThat(d -> d != null && "Sammel November.pdf".equals(d.getOriginalFilename())), eq("3-4"), any());
    }

    @Test
    void bearbeitenFehlerKommenAlsMessage() throws Exception {
        when(bearbeiten.bearbeiten(any(), any(), any(), any(), any()))
                .thenThrow(new UngueltigeEingabeException("Seite 7 gibt es in der PDF nicht. Sie hat 2 Seiten."))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Lohnabrechnung nicht gefunden."));

        mvc.perform(multipart(HttpMethod.PUT, "/api/lohnabrechnungen/42").file(PDF)
                        .param("bruttolohn", "2879.80").param("seiten", "7"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Seite 7 gibt es in der PDF nicht. Sie hat 2 Seiten."));
        mvc.perform(multipart(HttpMethod.PUT, "/api/lohnabrechnungen/" + Long.MAX_VALUE)
                        .param("bruttolohn", "2879.80"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Lohnabrechnung nicht gefunden."));
    }

    @Test
    void bearbeitenUngueltigeIdSqlInjectionUndXss400() throws Exception {
        mvc.perform(multipart(HttpMethod.PUT, "/api/lohnabrechnungen/abc").param("bruttolohn", "3000"))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(HttpMethod.PUT, "/api/lohnabrechnungen/42")
                        .param("bruttolohn", "'; DROP TABLE lohnabrechnung; --"))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(HttpMethod.PUT, "/api/lohnabrechnungen/42")
                        .param("bruttolohn", "<script>alert(1)</script>"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(bearbeiten);
    }

    // ==================== POST /vorschlag ====================

    @Test
    void vorschlag200MitAllenFeldern() throws Exception {
        when(vorschlag.vorschlag(any(), eq(3L), eq(2026), eq(11))).thenReturn(new LohnabrechnungVorschlagDto(
                true, 12, "3-4", new BigDecimal("2879.80"), 11, 2026, "Max Mustermann", null));

        mvc.perform(multipart("/api/lohnabrechnungen/vorschlag").file(PDF).param("mitarbeiterId", "3")
                        .param("jahr", "2026").param("monat", "11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kiVerfuegbar").value(true))
                .andExpect(jsonPath("$.seitenGesamt").value(12))
                .andExpect(jsonPath("$.seiten").value("3-4"))
                .andExpect(jsonPath("$.bruttolohn").value(2879.80))
                .andExpect(jsonPath("$.monat").value(11))
                .andExpect(jsonPath("$.jahr").value(2026))
                .andExpect(jsonPath("$.gefundenerName").value("Max Mustermann"))
                .andExpect(jsonPath("$.hinweis").isEmpty());
    }

    @Test
    void vorschlagOhneKiNullFelderWerdenMitgeschickt() throws Exception {
        String hinweis = "Zum Auslesen ist keine KI eingerichtet. Bitte Seiten und Bruttolohn selbst eintragen.";
        when(vorschlag.vorschlag(any(), eq(3L), isNull(), isNull()))
                .thenReturn(new LohnabrechnungVorschlagDto(false, 5, null, null, null, null, null, hinweis));

        mvc.perform(multipart("/api/lohnabrechnungen/vorschlag").file(PDF).param("mitarbeiterId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kiVerfuegbar").value(false))
                .andExpect(jsonPath("$.seiten").hasJsonPath())
                .andExpect(jsonPath("$.seiten").isEmpty())
                .andExpect(jsonPath("$.hinweis").value(hinweis));
    }

    @Test
    void vorschlagFehler400Und404() throws Exception {
        when(vorschlag.vorschlag(any(), any(), any(), any()))
                .thenThrow(new UngueltigeEingabeException("Bitte eine PDF-Datei auswählen."))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden."));

        mvc.perform(multipart("/api/lohnabrechnungen/vorschlag").param("mitarbeiterId", "3"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte eine PDF-Datei auswählen."));
        mvc.perform(multipart("/api/lohnabrechnungen/vorschlag").file(PDF).param("mitarbeiterId", "99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Mitarbeiter nicht gefunden."));
    }

    @Test
    void vorschlagUngueltigeIdsSqlInjectionUndXss400() throws Exception {
        mvc.perform(multipart("/api/lohnabrechnungen/vorschlag").file(PDF)
                        .param("mitarbeiterId", "'; DROP TABLE mitarbeiter; --"))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/lohnabrechnungen/vorschlag").file(PDF).param("mitarbeiterId", "3")
                        .param("monat", "<script>alert(1)</script>"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(vorschlag);
    }

    // ==================== Fassungen ====================

    @TempDir Path ordner;

    @Test
    void fassungenNeuesteZuerstMitAllenFeldern() throws Exception {
        when(fassungen.liste(42L)).thenReturn(List.of(
                new LohnabrechnungFassungDto(7L, LocalDateTime.of(2026, 11, 20, 10, 30), "Erika Musterfrau",
                        new BigDecimal("1000.00"), new BigDecimal("800.00"), "Sammel Oktober.pdf", true,
                        "/api/lohnabrechnungen/fassungen/7/download"),
                new LohnabrechnungFassungDto(5L, LocalDateTime.of(2026, 11, 1, 8, 0), null, null, null, null, false,
                        null)));

        mvc.perform(get("/api/lohnabrechnungen/42/fassungen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].ersetztAm").value("2026-11-20T10:30:00"))
                .andExpect(jsonPath("$[0].ersetztVon").value("Erika Musterfrau"))
                .andExpect(jsonPath("$[0].bruttolohn").value(1000.00))
                .andExpect(jsonPath("$[0].nettolohn").value(800.00))
                .andExpect(jsonPath("$[0].originalDateiname").value("Sammel Oktober.pdf"))
                .andExpect(jsonPath("$[0].hatPdf").value(true))
                .andExpect(jsonPath("$[0].downloadUrl").value("/api/lohnabrechnungen/fassungen/7/download"))
                .andExpect(jsonPath("$[1].hatPdf").value(false))
                .andExpect(jsonPath("$[1].downloadUrl").isEmpty());
    }

    @Test
    void fassungenUnbekannteAbrechnung404UndUngueltigeId400() throws Exception {
        when(fassungen.liste(99L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Lohnabrechnung nicht gefunden."));

        mvc.perform(get("/api/lohnabrechnungen/99/fassungen"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Lohnabrechnung nicht gefunden."));
        mvc.perform(get("/api/lohnabrechnungen/'; DROP TABLE lohnabrechnung; --/fassungen"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/lohnabrechnungen/fassungen/<script>/download"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void fassungHerunterladenInlineMitDateinamenOder404() throws Exception {
        Path datei = Files.write(ordner.resolve("alt.pdf"), "%PDF-1.7 alt".getBytes());
        when(fassungen.pdf(7L)).thenReturn(Optional.of(new PdfDatei(datei, "Sammel Oktober.pdf")));
        when(fassungen.pdf(8L)).thenReturn(Optional.empty());

        mvc.perform(get("/api/lohnabrechnungen/fassungen/7/download"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.startsWith("inline; filename=")))
                .andExpect(content().bytes("%PDF-1.7 alt".getBytes()));
        mvc.perform(get("/api/lohnabrechnungen/fassungen/8/download")).andExpect(status().isNotFound());
    }
}
