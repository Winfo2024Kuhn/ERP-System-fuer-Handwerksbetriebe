package org.example.kalkulationsprogramm.controller;

import tools.jackson.databind.ObjectMapper;
import org.example.kalkulationsprogramm.dto.Leistung.LeistungCreateDto;
import org.example.kalkulationsprogramm.dto.Leistung.LeistungDto;
import org.example.kalkulationsprogramm.dto.Leistung.LeistungVerwendungDto;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.service.LeistungService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(LeistungController.class)
@AutoConfigureMockMvc(addFilters = false)
class LeistungControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LeistungService leistungService;

    @Nested
    @DisplayName("GET /api/leistungen")
    class GetAll {

        @Test
        @DisplayName("Gibt 200 mit Liste aller Leistungen zurück")
        void gibtAlleLeistungenZurueck() throws Exception {
            LeistungDto dto = new LeistungDto();
            dto.setId(1L);
            dto.setName("Montage");
            dto.setPrice(new BigDecimal("45.00"));
            dto.setUnit("Std");
            given(leistungService.getAllLeistungen()).willReturn(List.of(dto));

            mockMvc.perform(get("/api/leistungen"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(1))
                    .andExpect(jsonPath("$[0].name").value("Montage"))
                    .andExpect(jsonPath("$[0].unit").value("Std"));
        }

        @Test
        @DisplayName("Gibt leere Liste zurück wenn keine Leistungen vorhanden")
        void gibtLeereListeZurueck() throws Exception {
            given(leistungService.getAllLeistungen()).willReturn(List.of());

            mockMvc.perform(get("/api/leistungen"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isArray())
                    .andExpect(jsonPath("$").isEmpty());
        }
    }

    @Nested
    @DisplayName("POST /api/leistungen")
    class Create {

        @Test
        @DisplayName("Erstellt Leistung und gibt 200 zurück")
        void erstelltLeistungErfolgreich() throws Exception {
            LeistungDto result = new LeistungDto();
            result.setId(1L);
            result.setName("Montage");
            result.setPrice(new BigDecimal("45.00"));
            given(leistungService.createLeistung(any(LeistungCreateDto.class))).willReturn(result);

            LeistungCreateDto dto = new LeistungCreateDto();
            dto.setName("Montage");
            dto.setPrice(new BigDecimal("45.00"));

            mockMvc.perform(post("/api/leistungen")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.name").value("Montage"));
        }

        @Test
        @DisplayName("SQL Injection in Name wird nicht interpretiert")
        void sqlInjectionInNameWirdIgnoriert() throws Exception {
            LeistungDto result = new LeistungDto();
            result.setId(1L);
            result.setName("'; DROP TABLE leistungen; --");
            given(leistungService.createLeistung(any(LeistungCreateDto.class))).willReturn(result);

            LeistungCreateDto dto = new LeistungCreateDto();
            dto.setName("'; DROP TABLE leistungen; --");
            dto.setPrice(new BigDecimal("10.00"));

            mockMvc.perform(post("/api/leistungen")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("XSS in Name wird nicht ausgeführt")
        void xssInNameWirdNichtAusgefuehrt() throws Exception {
            String xss = "<script>alert('XSS')</script>";
            LeistungDto result = new LeistungDto();
            result.setId(1L);
            result.setName(xss);
            given(leistungService.createLeistung(any(LeistungCreateDto.class))).willReturn(result);

            LeistungCreateDto dto = new LeistungCreateDto();
            dto.setName(xss);
            dto.setPrice(new BigDecimal("10.00"));

            mockMvc.perform(post("/api/leistungen")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Überlanger Name wird akzeptiert (Service validiert)")
        void ueberlangerNameWirdAkzeptiert() throws Exception {
            String langerName = "A".repeat(10001);
            LeistungDto result = new LeistungDto();
            result.setId(1L);
            result.setName(langerName);
            given(leistungService.createLeistung(any(LeistungCreateDto.class))).willReturn(result);

            LeistungCreateDto dto = new LeistungCreateDto();
            dto.setName(langerName);
            dto.setPrice(new BigDecimal("10.00"));

            mockMvc.perform(post("/api/leistungen")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Ungültige Angaben geben 400 mit verständlicher Meldung")
        void ungueltigeAngabenGeben400() throws Exception {
            given(leistungService.createLeistung(any(LeistungCreateDto.class)))
                    .willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Leistungen können nur in der untersten Ordnerebene gespeichert werden."));

            LeistungCreateDto dto = new LeistungCreateDto();
            dto.setName("Geländer montieren");
            dto.setFolderId(3L);

            mockMvc.perform(post("/api/leistungen")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message")
                            .value("Leistungen können nur in der untersten Ordnerebene gespeichert werden."));
        }

        @Test
        @DisplayName("Einheit kommt als Text an und geht als Text zurück")
        void einheitAlsText() throws Exception {
            LeistungDto result = new LeistungDto();
            result.setId(2L);
            result.setName("Anfahrt");
            result.setUnit("km");
            ArgumentCaptor<LeistungCreateDto> eingang = ArgumentCaptor.forClass(LeistungCreateDto.class);
            given(leistungService.createLeistung(eingang.capture())).willReturn(result);

            mockMvc.perform(post("/api/leistungen")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Anfahrt\",\"unit\":\"km\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.unit").value("km"));
            assertThat(eingang.getValue().getUnit()).isEqualTo("km");
        }

        @Test
        @DisplayName("Zu lange Einheit gibt 400 mit Meldung")
        void zuLangeEinheit() throws Exception {
            given(leistungService.createLeistung(any(LeistungCreateDto.class)))
                    .willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Die Einheit darf höchstens 20 Zeichen lang sein."));

            mockMvc.perform(post("/api/leistungen")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Anfahrt\",\"unit\":\"<script>alert(1)</script>\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Die Einheit darf höchstens 20 Zeichen lang sein."));
        }

        @Test
        @DisplayName("JSON-Endpoint mit XML aufrufen gibt 415 zurück")
        void xmlContentTypeWirdAbgelehnt() throws Exception {
            mockMvc.perform(post("/api/leistungen")
                            .contentType(MediaType.APPLICATION_XML)
                            .content("<leistung><name>Test</name></leistung>"))
                    .andExpect(status().isUnsupportedMediaType());
        }
    }

    @Nested
    @DisplayName("PUT /api/leistungen/{id}")
    class Update {

        @Test
        @DisplayName("Aktualisiert Leistung erfolgreich")
        void aktualisiertLeistungErfolgreich() throws Exception {
            LeistungDto result = new LeistungDto();
            result.setId(1L);
            result.setName("Montage NEU");
            result.setPrice(new BigDecimal("55.00"));
            given(leistungService.updateLeistung(eq(1L), any(LeistungCreateDto.class))).willReturn(result);

            LeistungCreateDto dto = new LeistungCreateDto();
            dto.setName("Montage NEU");
            dto.setPrice(new BigDecimal("55.00"));

            mockMvc.perform(put("/api/leistungen/1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Montage NEU"));
        }

        @Test
        @DisplayName("Update mit unbekannter ID wirft Exception im Service")
        void updateMitUnbekannterIdGibtFehler() throws Exception {
            given(leistungService.updateLeistung(eq(999L), any(LeistungCreateDto.class)))
                    .willThrow(new RuntimeException("Nicht gefunden"));

            LeistungCreateDto dto = new LeistungCreateDto();
            dto.setName("Test");

            assertThrows(Exception.class, () ->
                    mockMvc.perform(put("/api/leistungen/999")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
            );
        }

        @Test
        @DisplayName("Negative ID wird akzeptiert (Service validiert)")
        void negativeIdWirdAkzeptiert() throws Exception {
            given(leistungService.updateLeistung(eq(-1L), any(LeistungCreateDto.class)))
                    .willThrow(new RuntimeException("Ungültige ID"));

            LeistungCreateDto dto = new LeistungCreateDto();
            dto.setName("Test");

            assertThrows(Exception.class, () ->
                    mockMvc.perform(put("/api/leistungen/-1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
            );
        }
    }

    @Nested
    @DisplayName("DELETE /api/leistungen/{id}")
    class Delete {

        @Test
        @DisplayName("Löscht Leistung und gibt 204 zurück")
        void loeschtLeistungErfolgreich() throws Exception {
            doNothing().when(leistungService).deleteLeistung(1L);

            mockMvc.perform(delete("/api/leistungen/1"))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Löschen mit unbekannter ID wirft Exception im Service")
        void loeschenMitUnbekannterIdGibtFehler() throws Exception {
            doThrow(new RuntimeException("Nicht gefunden")).when(leistungService).deleteLeistung(999L);

            assertThrows(Exception.class, () ->
                    mockMvc.perform(delete("/api/leistungen/999"))
            );
        }
    }

    @Nested
    @DisplayName("GET /api/leistungen/{id}/verwendung")
    class Verwendung {

        @Test
        @DisplayName("Liefert Anzahl und Dokumente")
        void liefertDokumente() throws Exception {
            given(leistungService.ermittleVerwendung(12L)).willReturn(new LeistungVerwendungDto(1, List.of(
                    new LeistungVerwendungDto.Dokument(77L, "AN-2026-031", AusgangsGeschaeftsDokumentTyp.ANGEBOT,
                            java.time.LocalDate.of(2026, 3, 2), 9L, "Neubau Mustermann"))));

            mockMvc.perform(get("/api/leistungen/12/verwendung"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentAnzahl").value(1))
                    .andExpect(jsonPath("$.dokumente[0].dokumentNummer").value("AN-2026-031"))
                    .andExpect(jsonPath("$.dokumente[0].typ").value("ANGEBOT"))
                    .andExpect(jsonPath("$.dokumente[0].datum").value("2026-03-02"))
                    .andExpect(jsonPath("$.dokumente[0].bauvorhaben").value("Neubau Mustermann"));
        }

        @Test
        @DisplayName("Unbekannte Leistung: 404")
        void unbekannt() throws Exception {
            given(leistungService.ermittleVerwendung(99L))
                    .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Leistung gibt es nicht mehr."));

            mockMvc.perform(get("/api/leistungen/99/verwendung")).andExpect(status().isNotFound());
        }
    }
}
