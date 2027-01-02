package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.config.ClientIpConfig;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.StornoHinweisDto;
import org.example.kalkulationsprogramm.dto.DatensatzLockDto;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.stornoneuauflage.StornoNeuauflageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Storno und „Neue Rechnung aus Storno“ ({@link AusgangsDokumentStornoController}). */
@WebMvcTest(AusgangsDokumentStornoController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ ClientIpConfig.class, AusgangsDokumentAnfrageHilfe.class })
class AusgangsDokumentStornoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AusgangsGeschaeftsDokumentService service;

    @MockitoBean
    private StornoNeuauflageService stornoNeuauflageService;

    @MockitoBean
    private DatensatzLockService dokumentLockService;

    /** Auth-Token als Request-Principal (MockMvc ohne Filter, siehe AusgangsGeschaeftsDokumentControllerTest). */
    private UsernamePasswordAuthenticationToken testAuth() {
        FrontendUserPrincipal principal = new FrontendUserPrincipal(
                42L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.ADMIN));
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    private static AusgangsGeschaeftsDokumentService.StornoErgebnis ohneHinweise(AusgangsGeschaeftsDokument storno) {
        return new AusgangsGeschaeftsDokumentService.StornoErgebnis(storno, List.of(), null);
    }

    private AusgangsGeschaeftsDokumentResponseDto buildResponseDto(Long id, String nummer) {
        AusgangsGeschaeftsDokumentResponseDto dto = new AusgangsGeschaeftsDokumentResponseDto();
        dto.setId(id);
        dto.setDokumentNummer(nummer);
        dto.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        dto.setBetragNetto(new BigDecimal("1000.00"));
        dto.setBetragBrutto(new BigDecimal("1190.00"));
        dto.setBearbeitbar(true);
        return dto;
    }

    @Nested
    @DisplayName("POST /api/ausgangs-dokumente/{id}/storno")
    class Stornieren {

        @Test
        @DisplayName("Storniert Dokument erfolgreich")
        void storniertDokumentErfolgreich() throws Exception {
            AusgangsGeschaeftsDokument storno = new AusgangsGeschaeftsDokument();
            storno.setId(2L);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willReturn(ohneHinweise(storno));
            given(service.findById(2L)).willReturn(buildResponseDto(2L, "ST-2026-001"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentNummer").value("ST-2026-001"));
        }

        @Test
        @DisplayName("Liefert Hinweise zu betroffenen Schlussrechnungen neben der Stornorechnung")
        void liefertHinweiseZuSchlussrechnungen() throws Exception {
            AusgangsGeschaeftsDokument storno = new AusgangsGeschaeftsDokument();
            storno.setId(2L);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any()))
                    .willReturn(new AusgangsGeschaeftsDokumentService.StornoErgebnis(storno, List.of(
                            new StornoHinweisDto(StornoHinweisDto.Art.ENTWURF_PRUEFEN, "Schlussrechnung prüfen")), null));
            given(service.findById(2L)).willReturn(buildResponseDto(2L, "ST-2026-001"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentNummer").value("ST-2026-001"))
                    .andExpect(jsonPath("$.storno").doesNotExist())
                    .andExpect(jsonPath("$.hinweise[0].art").value("ENTWURF_PRUEFEN"))
                    .andExpect(jsonPath("$.hinweise[0].text").value("Schlussrechnung prüfen"));
        }

        @Test
        @DisplayName("Storno einer Gutschrift nennt den Nachlass an der bezahlten Rechnung")
        void hinweisZurBezahltenRechnung() throws Exception {
            AusgangsGeschaeftsDokument storno = new AusgangsGeschaeftsDokument();
            storno.setId(2L);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willReturn(
                    new AusgangsGeschaeftsDokumentService.StornoErgebnis(storno, List.of(), "50,00 € Nachlass"));
            given(service.findById(2L)).willReturn(buildResponseDto(2L, "ST-2026-001"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hinweis").value("50,00 € Nachlass"));
        }

        @Test
        @DisplayName("Ohne betroffene Schlussrechnung ist die Hinweisliste leer")
        void ohneSchlussrechnungLeereHinweise() throws Exception {
            AusgangsGeschaeftsDokument storno = new AusgangsGeschaeftsDokument();
            storno.setId(2L);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willReturn(ohneHinweise(storno));
            given(service.findById(2L)).willReturn(buildResponseDto(2L, "ST-2026-001"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hinweise").isArray())
                    .andExpect(jsonPath("$.hinweise").isEmpty());
        }

        @Test
        @DisplayName("Stornierung eines bereits stornierten Dokuments gibt 400")
        void doppelteStornierungGibt400() throws Exception {
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willThrow(new RuntimeException("Bereits storniert"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Versionskonflikt beim Stornieren gibt 409 mit Handwerker-Meldung zurück")
        void versionskonfliktBeimStornierenGibt409() throws Exception {
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any()))
                    .willThrow(new org.springframework.orm.ObjectOptimisticLockingFailureException(
                            AusgangsGeschaeftsDokument.class, 1L));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(
                            "Jemand anders hat diese Daten gerade gespeichert. Deine Änderungen wurden nicht übernommen — bitte neu laden."))
                    .andExpect(content().string(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("ObjectOptimisticLockingFailureException"))));
        }
    }

    @Nested
    @DisplayName("Storno: Bearbeiter, IP und Eingaben")
    class StornoBearbeiterUndEingaben {

        private static final String FREMDE_ID = "999";

        @Test
        @DisplayName("Storno: userId-Parameter wird ignoriert, Grund wird durchgereicht")
        void stornoIgnoriertUserIdParameter() throws Exception {
            AusgangsGeschaeftsDokument storno = new AusgangsGeschaeftsDokument();
            storno.setId(2L);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willReturn(ohneHinweise(storno));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno")
                            .principal(testAuth())
                            .param("userId", FREMDE_ID)
                            .param("grund", "Falscher Betrag"))
                    .andExpect(status().isOk());

            verify(service).stornierenMitHinweisen(eq(1L), eq(42L), any(), eq("Falscher Betrag"));
        }

        @Test
        @DisplayName("IP im Audit: X-Forwarded-For von einem nicht freigegebenen Absender wird ignoriert")
        void gefaelschtesXForwardedForWirdIgnoriert() throws Exception {
            AusgangsGeschaeftsDokument storno = new AusgangsGeschaeftsDokument();
            storno.setId(2L);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willReturn(ohneHinweise(storno));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno")
                            .principal(testAuth())
                            .header("X-Forwarded-For", "198.51.100.66")
                            .with(req -> {
                                req.setRemoteAddr("203.0.113.8");
                                return req;
                            }))
                    .andExpect(status().isOk());

            verify(service).stornierenMitHinweisen(eq(1L), eq(42L), eq("203.0.113.8"), any());
        }

        @Test
        @DisplayName("Ohne Anmeldung landet kein fremder Bearbeiter im Audit")
        void ohneAnmeldungKeinFremderBearbeiter() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willReturn(ohneHinweise(entity));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno").param("userId", FREMDE_ID))
                    .andExpect(status().isOk());

            verify(service).stornierenMitHinweisen(eq(1L), isNull(), any(), any());
        }

        @Test
        @DisplayName("SQL-Injection und XSS im Grund werden unverändert als Text durchgereicht")
        void boesartigeTexteWerdenNurDurchgereicht() throws Exception {
            String sql = "'; DROP TABLE ausgangs_geschaefts_dokument; --";
            String xss = "<script>alert(1)</script>";
            AusgangsGeschaeftsDokument storno = new AusgangsGeschaeftsDokument();
            storno.setId(1L);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willReturn(ohneHinweise(storno));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno").principal(testAuth()).param("grund", xss))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno").principal(testAuth()).param("grund", sql))
                    .andExpect(status().isOk());

            verify(service).stornierenMitHinweisen(eq(1L), eq(42L), any(), eq(xss));
            verify(service).stornierenMitHinweisen(eq(1L), eq(42L), any(), eq(sql));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, Long.MAX_VALUE})
        @DisplayName("Ungültige IDs: Storno meldet 400")
        void ungueltigeIds(long id) throws Exception {
            given(service.stornierenMitHinweisen(eq(id), any(), any(), any()))
                    .willThrow(new RuntimeException("Dokument nicht gefunden: " + id));

            mockMvc.perform(post("/api/ausgangs-dokumente/" + id + "/storno").principal(testAuth()))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("POST /api/ausgangs-dokumente/{id}/neu-aus-storno")
    class NeuAusStorno {

        private static final String PFAD = "/api/ausgangs-dokumente/{id}/neu-aus-storno";

        @Test
        @DisplayName("Liefert den neuen Entwurf mit Ersatz-Bezug und vergibt dem Aufrufer sofort das Lock")
        void liefertEntwurfUndLock() throws Exception {
            AusgangsGeschaeftsDokument neu = new AusgangsGeschaeftsDokument();
            neu.setId(20L);
            given(stornoNeuauflageService.neuAusStorno(eq(14L), eq(42L), any())).willReturn(neu);
            AusgangsGeschaeftsDokumentResponseDto dto = buildResponseDto(20L, "RE-2026-020");
            dto.setErsatzFuerId(14L);
            dto.setErsatzFuerNummer("RE-2026-014");
            given(service.findById(20L)).willReturn(dto);
            given(dokumentLockService.acquire(any(SperrbarerTyp.class), anyLong(), anyLong(), anyString()))
                    .willReturn(new DatensatzLockDto(DatensatzLockDto.ACQUIRED, 42L, "Max Mustermann", null, null));

            mockMvc.perform(post(PFAD, 14L).principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(20))
                    .andExpect(jsonPath("$.ersatzFuerId").value(14))
                    .andExpect(jsonPath("$.ersatzFuerNummer").value("RE-2026-014"))
                    .andExpect(jsonPath("$.ersetztDurchId").doesNotExist());

            verify(dokumentLockService).acquire(SperrbarerTyp.AUSGANG, 20L, 42L, "Max Mustermann");
        }

        @Test
        @DisplayName("Lock-Fehler macht den angelegten Entwurf nicht zu einem Fehler")
        void lockFehlerBleibt200() throws Exception {
            AusgangsGeschaeftsDokument neu = new AusgangsGeschaeftsDokument();
            neu.setId(21L);
            given(stornoNeuauflageService.neuAusStorno(eq(14L), eq(42L), any())).willReturn(neu);
            given(service.findById(21L)).willReturn(buildResponseDto(21L, "RE-2026-021"));
            given(dokumentLockService.acquire(any(SperrbarerTyp.class), anyLong(), anyLong(), anyString()))
                    .willThrow(new RuntimeException("Lock-DB nicht erreichbar"));

            mockMvc.perform(post(PFAD, 14L).principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentNummer").value("RE-2026-021"));
        }

        @ParameterizedTest
        @ValueSource(longs = { 0L, -1L, Long.MAX_VALUE })
        @DisplayName("Ungültige IDs → 404 als JSON")
        void ungueltigeIds(long id) throws Exception {
            given(stornoNeuauflageService.neuAusStorno(eq(id), any(), any())).willThrow(
                    new org.springframework.web.server.ResponseStatusException(
                            org.springframework.http.HttpStatus.NOT_FOUND, "Die Rechnung wurde nicht gefunden."));

            mockMvc.perform(post(PFAD, id).principal(testAuth()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Die Rechnung wurde nicht gefunden."));
            verify(dokumentLockService, never()).acquire(any(SperrbarerTyp.class), anyLong(), anyLong(), anyString());
        }

        @ParameterizedTest
        @ValueSource(strings = { "abc", "1' OR '1'='1", "<script>alert(1)</script>" })
        @DisplayName("Keine Zahl als ID (SQL-Injection-, XSS-Strings) → 4xx, der Service wird nicht gerufen")
        void keineZahl(String id) throws Exception {
            mockMvc.perform(post("/api/ausgangs-dokumente/" + java.net.URLEncoder.encode(id,
                            java.nio.charset.StandardCharsets.UTF_8) + "/neu-aus-storno").principal(testAuth()))
                    .andExpect(status().is4xxClientError());
            verify(stornoNeuauflageService, never()).neuAusStorno(any(), any(), any());
        }

        @Test
        @DisplayName("Fachliche Ablehnung (nicht storniert) → 400 als JSON {message}")
        void nichtStorniert400() throws Exception {
            given(stornoNeuauflageService.neuAusStorno(eq(14L), any(), any())).willThrow(
                    new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
                            "Nur stornierte Rechnungen lassen sich als Vorlage für eine neue Rechnung nutzen."));

            mockMvc.perform(post(PFAD, 14L).principal(testAuth()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message")
                            .value("Nur stornierte Rechnungen lassen sich als Vorlage für eine neue Rechnung nutzen."));
        }

        @Test
        @DisplayName("Schon ersetzt → 409 als JSON {message}")
        void schonErsetzt409() throws Exception {
            given(stornoNeuauflageService.neuAusStorno(eq(14L), any(), any())).willThrow(
                    new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
                            "Zu dieser Rechnung gibt es schon die neue Rechnung RE-2026-020. Bitte diese öffnen."));

            mockMvc.perform(post(PFAD, 14L).principal(testAuth()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message")
                            .value("Zu dieser Rechnung gibt es schon die neue Rechnung RE-2026-020. Bitte diese öffnen."));
        }
    }
}
