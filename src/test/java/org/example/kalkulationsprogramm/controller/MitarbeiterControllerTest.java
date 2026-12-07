package org.example.kalkulationsprogramm.controller;

import tools.jackson.databind.ObjectMapper;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterNotizDto;
import org.example.kalkulationsprogramm.service.MitarbeiterFilter;
import org.example.kalkulationsprogramm.service.MitarbeiterService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MitarbeiterController.class)
@AutoConfigureMockMvc(addFilters = false)
class MitarbeiterControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private MitarbeiterService service;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.BelegService belegService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.MitarbeiterSeiten mitarbeiterSeiten;

    private MitarbeiterDto buildMitarbeiterDto(Long id, String vorname, String nachname) {
        MitarbeiterDto dto = new MitarbeiterDto();
        dto.setId(id);
        dto.setVorname(vorname);
        dto.setNachname(nachname);
        dto.setAktiv(true);
        return dto;
    }

    @Nested
    @DisplayName("GET /api/mitarbeiter")
    class ListAll {

        @Test
        @DisplayName("Gibt 200 mit Mitarbeiterliste zurück")
        void gibtAlleMitarbeiterZurueck() throws Exception {
            given(service.list()).willReturn(List.of(
                    buildMitarbeiterDto(1L, "Max", "Muster"),
                    buildMitarbeiterDto(2L, "Anna", "Schmidt")));

            mockMvc.perform(get("/api/mitarbeiter"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].vorname").value("Max"))
                    .andExpect(jsonPath("$[1].vorname").value("Anna"));
        }
    }

    @Nested
    @DisplayName("GET /api/mitarbeiter/seite")
    class Seite {

        private org.example.kalkulationsprogramm.dto.Seite<MitarbeiterDto> seite(MitarbeiterDto... eintraege) {
            return new org.example.kalkulationsprogramm.dto.Seite<>(List.of(eintraege), 57, 1, 24);
        }

        @Test
        @DisplayName("Gibt Einträge, Gesamtzahl, Seite und Seitengröße zurück und reicht die Parameter durch")
        void gibtSeiteZurueck() throws Exception {
            given(mitarbeiterSeiten.seite(1, 24, new MitarbeiterFilter("max", null, null))).willReturn(seite(buildMitarbeiterDto(1L, "Max", "Mustermann")));

            mockMvc.perform(get("/api/mitarbeiter/seite").param("seite", "1").param("groesse", "24").param("suche", "max"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.eintraege[0].vorname").value("Max"))
                    .andExpect(jsonPath("$.gesamt").value(57))
                    .andExpect(jsonPath("$.seite").value(1))
                    .andExpect(jsonPath("$.seitenGroesse").value(24));
            org.mockito.Mockito.verify(service, org.mockito.Mockito.never()).findById(any());
        }

        @Test
        @DisplayName("Ohne Parameter: Seite 0 zu 24 Personen, ohne Suche und ohne Filter")
        void ohneParameter() throws Exception {
            given(mitarbeiterSeiten.seite(0, 24, MitarbeiterFilter.ALLE)).willReturn(seite());

            mockMvc.perform(get("/api/mitarbeiter/seite"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.eintraege").isEmpty());
        }

        @Test
        @DisplayName("Nicht-Admins bekommen keine Lohnbeträge, keine fremden Anmelde-Codes")
        void nichtAdminOhneLohn() throws Exception {
            MitarbeiterDto max = buildMitarbeiterDto(1L, "Max", "Mustermann");
            max.setStundenlohn(new java.math.BigDecimal("18.50"));
            max.setFesterMonatslohn(new java.math.BigDecimal("603.00"));
            max.setLoginToken("geheimer-code");
            given(mitarbeiterSeiten.seite(anyInt(), anyInt(), any())).willReturn(seite(max));

            mockMvc.perform(get("/api/mitarbeiter/seite").principal(anmeldung(false)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.eintraege[0].vorname").value("Max"))
                    .andExpect(jsonPath("$.eintraege[0].stundenlohn").doesNotExist())
                    .andExpect(jsonPath("$.eintraege[0].festerMonatslohn").doesNotExist())
                    .andExpect(jsonPath("$.eintraege[0].loginToken").doesNotExist());
        }

        @Test
        @DisplayName("SQL-Injection und XSS in der Suche gehen nur als Parameter weiter; Unsinn bei seite/groesse 400")
        void boeseEingaben() throws Exception {
            given(mitarbeiterSeiten.seite(anyInt(), anyInt(), any())).willReturn(seite());

            mockMvc.perform(get("/api/mitarbeiter/seite").param("suche", "'; DROP TABLE mitarbeiter; --"))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/mitarbeiter/seite").param("suche", "<script>alert(1)</script>"))
                    .andExpect(status().isOk());
            org.mockito.Mockito.verify(mitarbeiterSeiten).seite(0, 24,
                    new MitarbeiterFilter("'; DROP TABLE mitarbeiter; --", null, null));
            mockMvc.perform(get("/api/mitarbeiter/seite").param("seite", "abc"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/mitarbeiter/seite").param("groesse", "<script>"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Abteilung und Aktiv werden zusammen mit der Suche durchgereicht")
        void filterWerdenDurchgereicht() throws Exception {
            given(mitarbeiterSeiten.seite(anyInt(), anyInt(), any())).willReturn(seite());

            mockMvc.perform(get("/api/mitarbeiter/seite").param("suche", "must").param("abteilungId", "7")
                    .param("aktiv", "true"))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/mitarbeiter/seite").param("aktiv", "false"))
                    .andExpect(status().isOk());

            org.mockito.Mockito.verify(mitarbeiterSeiten).seite(0, 24, new MitarbeiterFilter("must", 7L, true));
            org.mockito.Mockito.verify(mitarbeiterSeiten).seite(0, 24, new MitarbeiterFilter(null, null, false));
        }

        @Test
        @DisplayName("Abteilung 0, negativ oder kein Zahlwert: 400 mit verständlicher Meldung, keine Abfrage")
        void ungueltigeAbteilung() throws Exception {
            for (String id : List.of("0", "-1")) {
                mockMvc.perform(get("/api/mitarbeiter/seite").param("abteilungId", id))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.message").value("Ungültige Abteilung."));
            }
            mockMvc.perform(get("/api/mitarbeiter/seite").param("abteilungId", "'; DROP TABLE abteilung; --"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/mitarbeiter/seite").param("aktiv", "<script>alert(1)</script>"))
                    .andExpect(status().isBadRequest());
            org.mockito.Mockito.verifyNoInteractions(mitarbeiterSeiten);
        }
    }

    @Nested
    @DisplayName("GET /api/mitarbeiter/{id}")
    class GetById {

        @Test
        @DisplayName("Gibt 200 mit Mitarbeiter zurück")
        void gibtMitarbeiterZurueck() throws Exception {
            given(service.findById(1L)).willReturn(Optional.of(buildMitarbeiterDto(1L, "Max", "Muster")));

            mockMvc.perform(get("/api/mitarbeiter/1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.vorname").value("Max"));
        }

        @Test
        @DisplayName("Gibt 404 bei unbekannter ID zurück")
        void gibt404BeiUnbekannterIdZurueck() throws Exception {
            given(service.findById(999L)).willReturn(Optional.empty());

            mockMvc.perform(get("/api/mitarbeiter/999"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Ungültige ID (Long.MAX_VALUE)")
        void ungueltigeIdMaxValue() throws Exception {
            given(service.findById(Long.MAX_VALUE)).willReturn(Optional.empty());

            mockMvc.perform(get("/api/mitarbeiter/" + Long.MAX_VALUE))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("POST /api/mitarbeiter")
    class Create {

        @Test
        @DisplayName("Erstellt Mitarbeiter und gibt 200 zurück")
        void erstelltMitarbeiterErfolgreich() throws Exception {
            MitarbeiterDto result = buildMitarbeiterDto(1L, "Max", "Muster");
            given(service.save(isNull(), any(MitarbeiterErstellenDto.class), anyBoolean())).willReturn(result);

            MitarbeiterErstellenDto dto = new MitarbeiterErstellenDto();
            dto.setVorname("Max");
            dto.setNachname("Muster");

            mockMvc.perform(post("/api/mitarbeiter")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.vorname").value("Max"));
        }

        @Test
        @DisplayName("SQL Injection im Vornamen wird nicht interpretiert")
        void sqlInjectionImVornameWirdIgnoriert() throws Exception {
            String sqlInject = "'; DROP TABLE mitarbeiter; --";
            MitarbeiterDto result = buildMitarbeiterDto(1L, sqlInject, "Test");
            given(service.save(isNull(), any(MitarbeiterErstellenDto.class), anyBoolean())).willReturn(result);

            MitarbeiterErstellenDto dto = new MitarbeiterErstellenDto();
            dto.setVorname(sqlInject);
            dto.setNachname("Test");

            mockMvc.perform(post("/api/mitarbeiter")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("XSS im Namen wird nicht ausgeführt")
        void xssImNamenWirdIgnoriert() throws Exception {
            String xss = "<script>alert('XSS')</script>";
            MitarbeiterDto result = buildMitarbeiterDto(1L, xss, "Test");
            given(service.save(isNull(), any(MitarbeiterErstellenDto.class), anyBoolean())).willReturn(result);

            MitarbeiterErstellenDto dto = new MitarbeiterErstellenDto();
            dto.setVorname(xss);
            dto.setNachname("Test");

            mockMvc.perform(post("/api/mitarbeiter")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Überlanger Vorname wird akzeptiert (Service validiert)")
        void ueberlangerVornameWirdAkzeptiert() throws Exception {
            String lang = "A".repeat(10001);
            MitarbeiterDto result = buildMitarbeiterDto(1L, lang, "Test");
            given(service.save(isNull(), any(MitarbeiterErstellenDto.class), anyBoolean())).willReturn(result);

            MitarbeiterErstellenDto dto = new MitarbeiterErstellenDto();
            dto.setVorname(lang);
            dto.setNachname("Test");

            mockMvc.perform(post("/api/mitarbeiter")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("XML Content-Type wird abgelehnt")
        void xmlContentTypeWirdAbgelehnt() throws Exception {
            mockMvc.perform(post("/api/mitarbeiter")
                            .contentType(MediaType.APPLICATION_XML)
                            .content("<mitarbeiter />"))
                    .andExpect(status().isUnsupportedMediaType());
        }
    }

    @Nested
    @DisplayName("PUT /api/mitarbeiter/{id}")
    class Update {

        @Test
        @DisplayName("Aktualisiert Mitarbeiter erfolgreich")
        void aktualisiertMitarbeiterErfolgreich() throws Exception {
            MitarbeiterDto result = buildMitarbeiterDto(1L, "Max", "Müller");
            given(service.save(eq(1L), any(MitarbeiterErstellenDto.class), anyBoolean())).willReturn(result);

            MitarbeiterErstellenDto dto = new MitarbeiterErstellenDto();
            dto.setVorname("Max");
            dto.setNachname("Müller");

            mockMvc.perform(put("/api/mitarbeiter/1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.nachname").value("Müller"));
        }
    }

    @Nested
    @DisplayName("DELETE /api/mitarbeiter/{id}")
    class Delete {

        @Test
        @DisplayName("Löscht Mitarbeiter und gibt 204 zurück")
        void loeschtMitarbeiterErfolgreich() throws Exception {
            doNothing().when(service).delete(1L);

            mockMvc.perform(delete("/api/mitarbeiter/1"))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Löschen mit unbekannter ID gibt 404 zurück")
        void loeschenMitUnbekannterIdGibt404() throws Exception {
            doThrow(new RuntimeException("Nicht gefunden")).when(service).delete(999L);

            mockMvc.perform(delete("/api/mitarbeiter/999"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("POST /api/mitarbeiter/{id}/dokumente")
    class UploadDokument {

        @Test
        @DisplayName("Dokument-Upload gibt 200 zurück")
        void uploadDokumentErfolgreich() throws Exception {
            MitarbeiterDokumentResponseDto result = new MitarbeiterDokumentResponseDto();
            result.setId(1L);
            result.setOriginalDateiname("vertrag.pdf");
            given(service.uploadDokument(eq(1L), any(), isNull())).willReturn(result);

            MockMultipartFile file = new MockMultipartFile("datei", "vertrag.pdf",
                    MediaType.APPLICATION_PDF_VALUE, "pdf-content".getBytes());

            mockMvc.perform(multipart("/api/mitarbeiter/1/dokumente").file(file))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.originalDateiname").value("vertrag.pdf"));
        }
    }

    @Nested
    @DisplayName("GET /api/mitarbeiter/{id}/dokumente")
    class ListDokumente {

        @Test
        @DisplayName("Gibt Dokumentenliste zurück")
        void gibtDokumenteZurueck() throws Exception {
            MitarbeiterDokumentResponseDto dok = new MitarbeiterDokumentResponseDto();
            dok.setId(1L);
            dok.setOriginalDateiname("vertrag.pdf");
            given(service.listDokumente(1L)).willReturn(List.of(dok));

            mockMvc.perform(get("/api/mitarbeiter/1/dokumente"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].originalDateiname").value("vertrag.pdf"));
        }
    }

    @Nested
    @DisplayName("GET /api/mitarbeiter/by-token/{token}")
    class GetByToken {

        @Test
        @DisplayName("Gibt Mitarbeiter für gültigen Token zurück")
        void gibtMitarbeiterFuerGueltigesTokenZurueck() throws Exception {
            given(service.findByToken("abc123")).willReturn(Optional.of(buildMitarbeiterDto(1L, "Max", "Muster")));

            mockMvc.perform(get("/api/mitarbeiter/by-token/abc123"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.vorname").value("Max"));
        }

        @Test
        @DisplayName("Gibt 404 für ungültigen Token zurück")
        void gibt404FuerUngueltigesTokenZurueck() throws Exception {
            given(service.findByToken("invalid")).willReturn(Optional.empty());

            mockMvc.perform(get("/api/mitarbeiter/by-token/invalid"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("Notizen Endpoints")
    class Notizen {

        @Test
        @DisplayName("GET /api/mitarbeiter/{id}/notizen gibt Notizliste zurück")
        void gibtNotizenZurueck() throws Exception {
            MitarbeiterNotizDto notiz = new MitarbeiterNotizDto(1L, "Test Notiz", LocalDateTime.now(), 1L);
            given(service.listNotizen(1L)).willReturn(List.of(notiz));

            mockMvc.perform(get("/api/mitarbeiter/1/notizen"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].inhalt").value("Test Notiz"));
        }

        @Test
        @DisplayName("POST /api/mitarbeiter/{id}/notizen erstellt Notiz")
        void erstelltNotizErfolgreich() throws Exception {
            MitarbeiterNotizDto result = new MitarbeiterNotizDto(1L, "Neue Notiz", LocalDateTime.now(), 1L);
            given(service.createNotiz(eq(1L), any(String.class))).willReturn(result);

            mockMvc.perform(post("/api/mitarbeiter/1/notizen")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("\"Neue Notiz\""))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.inhalt").value("Neue Notiz"));
        }

        @Test
        @DisplayName("DELETE /api/mitarbeiter/notizen/{notizId} löscht Notiz")
        void loeschtNotizErfolgreich() throws Exception {
            doNothing().when(service).deleteNotiz(1L);

            mockMvc.perform(delete("/api/mitarbeiter/notizen/1"))
                    .andExpect(status().isNoContent());
        }
    }

    @Nested
    @DisplayName("QR-Code und Token Endpoints")
    class QrCodeUndToken {

        @Test
        @DisplayName("POST /api/mitarbeiter/{id}/regenerate-token gibt neuen Token zurück")
        void regeneriertTokenErfolgreich() throws Exception {
            given(service.generateLoginToken(1L)).willReturn("new-token-abc");

            mockMvc.perform(post("/api/mitarbeiter/1/regenerate-token").principal(anmeldung(true)))
                    .andExpect(status().isOk())
                    .andExpect(content().string("new-token-abc"));
        }

        @Test
        @DisplayName("POST /api/mitarbeiter/{id}/regenerate-token gibt 404 bei unbekannter ID")
        void regeneriertTokenGibt404BeiUnbekannterId() throws Exception {
            given(service.generateLoginToken(999L)).willThrow(new RuntimeException("Nicht gefunden"));

            mockMvc.perform(post("/api/mitarbeiter/999/regenerate-token").principal(anmeldung(true)))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Anmelde-Codes anderer Mitarbeiter: nur Admins (QR-Code, neuer Code, Liste)")
        void fremdeCodesNurFuerAdmins() throws Exception {
            var benutzer = anmeldung(false);
            var eigener = new org.example.kalkulationsprogramm.domain.Mitarbeiter();
            eigener.setId(2L);
            given(belegService.findCaller(null, benutzer)).willReturn(eigener);
            MitarbeiterDto kollege = buildMitarbeiterDto(1L, "Erika", "Mustermann");
            kollege.setLoginToken("12345678-1234-4234-8234-123456789abc");
            MitarbeiterDto selbst = buildMitarbeiterDto(2L, "Max", "Mustermann");
            selbst.setLoginToken("87654321-4321-4321-8321-cba987654321");
            given(service.list()).willReturn(List.of(kollege, selbst));

            mockMvc.perform(post("/api/mitarbeiter/1/regenerate-token").principal(benutzer))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/mitarbeiter/1/qr-code").principal(benutzer))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/mitarbeiter").principal(benutzer))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].loginToken").doesNotExist())
                    .andExpect(jsonPath("$[1].loginToken").value("87654321-4321-4321-8321-cba987654321"));
            org.mockito.Mockito.verify(service, org.mockito.Mockito.never()).generateLoginToken(1L);
        }

        @Test
        @DisplayName("Admin sieht alle Codes, eigener Code und QR-Code sind erlaubt")
        void adminUndEigenerCode() throws Exception {
            MitarbeiterDto kollege = buildMitarbeiterDto(1L, "Erika", "Mustermann");
            kollege.setLoginToken("12345678-1234-4234-8234-123456789abc");
            given(service.findById(1L)).willReturn(Optional.of(kollege));
            given(service.generateQrCode(1L, 300, 300)).willReturn(new byte[] { 1 });

            mockMvc.perform(get("/api/mitarbeiter/1").principal(anmeldung(true)))
                    .andExpect(jsonPath("$.loginToken").value("12345678-1234-4234-8234-123456789abc"));
            mockMvc.perform(get("/api/mitarbeiter/1/qr-code").principal(anmeldung(true)))
                    .andExpect(status().isOk());

            var benutzer = anmeldung(false);
            var eigener = new org.example.kalkulationsprogramm.domain.Mitarbeiter();
            eigener.setId(1L);
            given(belegService.findCaller(null, benutzer)).willReturn(eigener);
            mockMvc.perform(get("/api/mitarbeiter/1/qr-code").principal(benutzer))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/mitarbeiter/1/qr-code"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("Lohndaten nur für Admins")
    class Lohndaten {

        private MitarbeiterDto mitLohn() {
            MitarbeiterDto dto = buildMitarbeiterDto(1L, "Max", "Mustermann");
            dto.setStundenlohn(new java.math.BigDecimal("18.50"));
            dto.setFesterMonatslohn(new java.math.BigDecimal("603.00"));
            dto.setMonatslohnAktuell(new java.math.BigDecimal("603.00"));
            dto.setKalkulatorischerLohnMonat(new java.math.BigDecimal("5000.00"));
            dto.setGeldwertVorteilMonat(new java.math.BigDecimal("300.00"));
            dto.setProduktiveStundenProWoche(new java.math.BigDecimal("30.00"));
            dto.setLohnart("MONATSLOHN");
            return dto;
        }

        @Test
        @DisplayName("Nicht-Admins bekommen keine Lohnbeträge (Liste, Einzelansicht, Speichern, Handy)")
        void nichtAdminSiehtKeinenLohn() throws Exception {
            var benutzer = anmeldung(false);
            given(service.list()).willReturn(List.of(mitLohn()));
            given(service.findById(1L)).willReturn(Optional.of(mitLohn()));
            given(service.findByToken("abc123")).willReturn(Optional.of(mitLohn()));
            given(service.save(eq(1L), any(MitarbeiterErstellenDto.class), anyBoolean())).willReturn(mitLohn());

            for (var anfrage : List.of(get("/api/mitarbeiter").principal(benutzer),
                    get("/api/mitarbeiter/1").principal(benutzer))) {
                mockMvc.perform(anfrage).andExpect(status().isOk())
                        .andExpect(jsonPath("$..stundenlohn").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.nullValue())))
                        .andExpect(jsonPath("$..festerMonatslohn").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.nullValue())))
                        .andExpect(jsonPath("$..monatslohnAktuell").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.nullValue())))
                        .andExpect(jsonPath("$..kalkulatorischerLohnMonat").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.nullValue())))
                        .andExpect(jsonPath("$..geldwertVorteilMonat").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.nullValue())))
                        .andExpect(jsonPath("$..produktiveStundenProWoche").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.nullValue())))
                        .andExpect(jsonPath("$..vorname").value(org.hamcrest.Matchers.hasItem("Max")));
            }
            mockMvc.perform(put("/api/mitarbeiter/1").principal(benutzer).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"vorname\":\"Max\",\"nachname\":\"Mustermann\",\"stundenlohn\":99}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.stundenlohn").doesNotExist());
            org.mockito.Mockito.verify(service).save(eq(1L), any(MitarbeiterErstellenDto.class), eq(false));
            mockMvc.perform(get("/api/mitarbeiter/by-token/abc123"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.stundenlohn").doesNotExist())
                    .andExpect(jsonPath("$.monatslohnAktuell").doesNotExist());
        }

        @Test
        @DisplayName("Admins sehen und speichern die Lohnfelder")
        void adminSiehtLohn() throws Exception {
            var admin = anmeldung(true);
            given(service.findById(1L)).willReturn(Optional.of(mitLohn()));
            given(service.save(eq(1L), any(MitarbeiterErstellenDto.class), anyBoolean())).willReturn(mitLohn());

            mockMvc.perform(get("/api/mitarbeiter/1").principal(admin))
                    .andExpect(jsonPath("$.stundenlohn").value(18.50))
                    .andExpect(jsonPath("$.kalkulatorischerLohnMonat").value(5000.00))
                    .andExpect(jsonPath("$.produktiveStundenProWoche").value(30.00));
            mockMvc.perform(put("/api/mitarbeiter/1").principal(admin).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"vorname\":\"Max\",\"nachname\":\"Mustermann\"}"))
                    .andExpect(status().isOk());
            org.mockito.Mockito.verify(service).save(eq(1L), any(MitarbeiterErstellenDto.class), eq(true));
        }
    }

    private static org.springframework.security.core.Authentication anmeldung(boolean admin) {
        var principal = new org.example.kalkulationsprogramm.config.FrontendUserPrincipal(5L, "max.mustermann",
                "Max Mustermann", "hash", true,
                java.util.Set.of(admin ? org.example.kalkulationsprogramm.domain.FrontendUserRole.ADMIN
                        : org.example.kalkulationsprogramm.domain.FrontendUserRole.USER));
        return new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
    }
}
