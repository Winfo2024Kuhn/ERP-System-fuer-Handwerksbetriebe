package org.example.kalkulationsprogramm.controller;

import tools.jackson.databind.ObjectMapper;
import org.example.kalkulationsprogramm.config.ClientIpConfig;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentUpdateDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.StornoHinweisDto;
import org.example.kalkulationsprogramm.dto.DatensatzLockDto;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AusgangsGeschaeftsDokumentController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ClientIpConfig.class)
class AusgangsGeschaeftsDokumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AusgangsGeschaeftsDokumentService service;

    @MockitoBean
    private DokumentFreigabeService dokumentFreigabeService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.FreigabeAbloesungService freigabeAbloesungService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService auditService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.AutoMahnVersandService autoMahnVersandService;

    @MockitoBean
    private DatensatzLockService dokumentLockService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.dokumentstand.DokumentStandService standService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.dokumentstand.WiederherstellungsZaehlerPruefung zaehlerPruefung;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.stornoneuauflage.StornoNeuauflageService stornoNeuauflageService;

    /**
     * MockMvc-Tests laufen mit `addFilters = false`, daher wird der
     * `Authentication`-Parameter im Controller nicht aus dem SecurityContext
     * aufgeloest. Wir setzen den Auth-Token deshalb direkt als Request-
     * Principal — Springs ServletRequestMethodArgumentResolver liest den von
     * dort, weil UsernamePasswordAuthenticationToken auch java.security.Principal
     * implementiert.
     */
    private UsernamePasswordAuthenticationToken testAuth() {
        FrontendUserPrincipal principal = new FrontendUserPrincipal(
                42L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.ADMIN));
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    @BeforeEach
    void mockLockHeld() {
        // Speichern erfordert ein gehaltenes Lock — per Default fuer alle Tests
        // freischalten. Tests, die 409 testen wollen, ueberschreiben lokal.
        given(dokumentLockService.isHeldBy(any(SperrbarerTyp.class), anyLong(), anyLong())).willReturn(true);
    }

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    private static AusgangsGeschaeftsDokumentService.StornoErgebnis ohneHinweise(AusgangsGeschaeftsDokument storno) {
        return new AusgangsGeschaeftsDokumentService.StornoErgebnis(storno, List.of());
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
    @DisplayName("GET /api/ausgangs-dokumente/{projekt|anfrage}/{id}/geerbte-rechnungsadresse")
    class GeerbteRechnungsadresse {

        private static final String ADRESSE = "Max Mustermann\nMusterweg 1\n12345 Musterstadt";

        @Test
        @DisplayName("Projekt: Gibt 200 mit geerbter Adresse zurück")
        void projektGibtAdresseZurueck() throws Exception {
            given(service.findGeerbteRechnungsadresse(5L, null)).willReturn(ADRESSE);

            mockMvc.perform(get("/api/ausgangs-dokumente/projekt/5/geerbte-rechnungsadresse"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rechnungsadresseOverride").value(ADRESSE));
        }

        @Test
        @DisplayName("Projekt: Gibt 200 mit null zurück wenn keine Adresse bearbeitet wurde")
        void projektGibtNullZurueckWennKeineBearbeiteteAdresse() throws Exception {
            given(service.findGeerbteRechnungsadresse(5L, null)).willReturn(null);

            mockMvc.perform(get("/api/ausgangs-dokumente/projekt/5/geerbte-rechnungsadresse"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rechnungsadresseOverride").value(org.hamcrest.Matchers.nullValue()));
        }

        @Test
        @DisplayName("Anfrage: Gibt 200 mit geerbter Adresse zurück")
        void anfrageGibtAdresseZurueck() throws Exception {
            given(service.findGeerbteRechnungsadresseFuerAnfrage(7L)).willReturn(ADRESSE);

            mockMvc.perform(get("/api/ausgangs-dokumente/anfrage/7/geerbte-rechnungsadresse"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rechnungsadresseOverride").value(ADRESSE));
        }

        @Test
        @DisplayName("Nicht-numerische ID wird mit 400 abgelehnt")
        void nichtNumerischeIdWirdAbgelehnt() throws Exception {
            mockMvc.perform(get("/api/ausgangs-dokumente/projekt/abc/geerbte-rechnungsadresse"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Unbekannte/negative ID liefert 200 mit null (kein Datenleck)")
        void negativeIdLiefertNull() throws Exception {
            given(service.findGeerbteRechnungsadresse(-1L, null)).willReturn(null);

            mockMvc.perform(get("/api/ausgangs-dokumente/projekt/-1/geerbte-rechnungsadresse"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rechnungsadresseOverride").value(org.hamcrest.Matchers.nullValue()));
        }
    }

    @Nested
    @DisplayName("GET /api/ausgangs-dokumente/{id}")
    class GetById {

        @Test
        @DisplayName("Gibt 200 mit Dokument zurück")
        void gibtDokumentZurueck() throws Exception {
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));

            mockMvc.perform(get("/api/ausgangs-dokumente/1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentNummer").value("RE-2026-001"));
        }

        @Test
        @DisplayName("Gibt 404 bei unbekannter ID")
        void gibt404BeiUnbekannterId() throws Exception {
            given(service.findById(999L)).willReturn(null);

            mockMvc.perform(get("/api/ausgangs-dokumente/999"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Ungültige ID Long.MAX_VALUE")
        void ungueltigeIdMaxValue() throws Exception {
            given(service.findById(Long.MAX_VALUE)).willReturn(null);

            mockMvc.perform(get("/api/ausgangs-dokumente/" + Long.MAX_VALUE))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("GET /api/ausgangs-dokumente/{id}/freigabe-audit")
    class FreigabeAudit {

        @Test
        @DisplayName("Auftragsbestätigung liefert den Annahme-Nachweis des Angebots")
        void liefertNachweis() throws Exception {
            given(dokumentFreigabeService.findAuditFuerAusgangsDokument(124L)).willReturn(java.util.Optional.of(
                    org.example.kalkulationsprogramm.dto.Freigabe.FreigabeAuditDto.builder()
                            .status("ACCEPTED").dokumentArt("Angebot").dokumentNummer("AG-2026-0021")
                            .unterzeichnerName("Max Mustermann").vorzeitigerBeginn(false).build()));

            mockMvc.perform(get("/api/ausgangs-dokumente/124/freigabe-audit"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentNummer").value("AG-2026-0021"))
                    .andExpect(jsonPath("$.vorzeitigerBeginn").value(false));
        }

        @Test
        @DisplayName("Ohne Online-Annahme 404, auch bei ungültigen IDs")
        void ohneAnnahme404() throws Exception {
            given(dokumentFreigabeService.findAuditFuerAusgangsDokument(org.mockito.ArgumentMatchers.anyLong()))
                    .willReturn(java.util.Optional.empty());

            mockMvc.perform(get("/api/ausgangs-dokumente/999/freigabe-audit")).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/ausgangs-dokumente/0/freigabe-audit")).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/ausgangs-dokumente/" + Long.MAX_VALUE + "/freigabe-audit"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Nicht-numerische ID (SQL-Injection) wird abgewiesen")
        void sqlInjectionAbgewiesen() throws Exception {
            mockMvc.perform(get("/api/ausgangs-dokumente/1;DROP TABLE x/freigabe-audit"))
                    .andExpect(status().is4xxClientError());
        }
    }

    @Nested
    @DisplayName("GET /api/ausgangs-dokumente/projekt/{projektId}")
    class GetByProjekt {

        @Test
        @DisplayName("Gibt Dokumente eines Projekts zurück")
        void gibtDokumenteFuerProjektZurueck() throws Exception {
            given(service.findByProjekt(42L)).willReturn(List.of(buildResponseDto(1L, "RE-2026-001")));

            mockMvc.perform(get("/api/ausgangs-dokumente/projekt/42"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].dokumentNummer").value("RE-2026-001"));
        }
    }

    @Nested
    @DisplayName("GET /api/ausgangs-dokumente/anfrage/{anfrageId}")
    class GetByAnfrage {

        @Test
        @DisplayName("Gibt Dokumente eines Anfrages zurück")
        void gibtDokumenteFuerAnfrageZurueck() throws Exception {
            given(service.findByAnfrage(10L)).willReturn(List.of(buildResponseDto(1L, "RE-2026-001")));

            mockMvc.perform(get("/api/ausgangs-dokumente/anfrage/10"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].dokumentNummer").value("RE-2026-001"));
        }
    }

    @Nested
    @DisplayName("POST /api/ausgangs-dokumente")
    class Create {

        @Test
        @DisplayName("Erstellt Dokument und gibt 200 zurück")
        void erstelltDokumentErfolgreich() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), any(), any())).willReturn(entity);
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));

            AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
            dto.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            dto.setBetragNetto(new BigDecimal("1000.00"));
            dto.setMwstSatz(new BigDecimal("19.00"));

            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentNummer").value("RE-2026-001"));
        }

        @Test
        @DisplayName("Vergibt Soft-Lock automatisch fuer authentifizierten Ersteller")
        void vergibtLockFuerErsteller() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(7L);
            given(service.erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), any(), any())).willReturn(entity);
            given(service.findById(7L)).willReturn(buildResponseDto(7L, "RE-2026-007"));
            given(dokumentLockService.acquire(any(SperrbarerTyp.class), anyLong(), anyLong(), anyString()))
                    .willReturn(new DatensatzLockDto(
                            DatensatzLockDto.ACQUIRED,
                            42L, "Max Mustermann", null, null));

            AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
            dto.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            dto.setBetragNetto(new BigDecimal("500.00"));

            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentNummer").value("RE-2026-007"));

            verify(dokumentLockService).acquire(
                    eq(SperrbarerTyp.AUSGANG),
                    eq(7L),
                    eq(42L),
                    eq("Max Mustermann"));
        }

        @Test
        @DisplayName("Ohne Authentication wird kein Lock vergeben")
        void ohneAuthKeinLock() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(8L);
            given(service.erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), any(), any())).willReturn(entity);
            given(service.findById(8L)).willReturn(buildResponseDto(8L, "RE-2026-008"));

            AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
            dto.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            dto.setBetragNetto(new BigDecimal("500.00"));

            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());

            verify(dokumentLockService, never()).acquire(any(SperrbarerTyp.class), anyLong(), anyLong(), anyString());
        }

        @Test
        @DisplayName("Lock-Service-Fehler nach Create bleibt 200, Dokument ist erzeugt")
        void lockServiceWirftAusnahme() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(9L);
            given(service.erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), any(), any())).willReturn(entity);
            given(service.findById(9L)).willReturn(buildResponseDto(9L, "RE-2026-009"));
            given(dokumentLockService.acquire(any(SperrbarerTyp.class), anyLong(), anyLong(), anyString()))
                    .willThrow(new RuntimeException("Lock-DB nicht erreichbar"));

            AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
            dto.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            dto.setBetragNetto(new BigDecimal("500.00"));

            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentNummer").value("RE-2026-009"));
        }

        @Test
        @DisplayName("Erstellung mit ungültigen Daten gibt 400 zurück")
        void erstellungMitUngueltigemDtoGibt400() throws Exception {
            given(service.erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), any(), any()))
                    .willThrow(new RuntimeException("Betrag muss positiv sein"));

            AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
            dto.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            dto.setBetragNetto(new BigDecimal("-100.00"));

            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("SQL Injection im Betreff")
        void sqlInjectionImBetreff() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), any(), any())).willReturn(entity);
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-001"));

            AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
            dto.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            dto.setBetreff("'; DROP TABLE dokumente; --");
            dto.setBetragNetto(new BigDecimal("100.00"));

            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("XSS in HTML-Inhalt")
        void xssInHtmlInhalt() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), any(), any())).willReturn(entity);
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-001"));

            AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
            dto.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
            dto.setHtmlInhalt("<script>alert('XSS')</script>");
            dto.setBetragNetto(new BigDecimal("100.00"));

            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("XML Content-Type wird abgelehnt")
        void xmlContentTypeWirdAbgelehnt() throws Exception {
            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .contentType(MediaType.APPLICATION_XML)
                            .content("<doc />"))
                    .andExpect(status().isUnsupportedMediaType());
        }
    }

    @Nested
    @DisplayName("PUT /api/ausgangs-dokumente/{id}")
    class Update {

        @Test
        @DisplayName("Aktualisiert Dokument erfolgreich")
        void aktualisiertDokumentErfolgreich() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.aktualisieren(eq(1L), any(AusgangsGeschaeftsDokumentUpdateDto.class))).willReturn(entity);
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));

            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Aktualisiert");
            dto.setBetragNetto(new BigDecimal("2000.00"));

            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
            verify(standService).merkeBearbeitung(1L, 42L);
        }

        @Test
        @DisplayName("Editor kennt ein Zurücksetzen auf einen älteren Stand nicht: 409 JSON, nichts gespeichert")
        void veralteterWiederherstellungsZaehlerGibt409() throws Exception {
            org.mockito.Mockito.doThrow(new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Dieses Dokument wurde inzwischen auf einen älteren "
                    + "Stand zurückgesetzt. Ihre letzte Änderung wurde nicht gespeichert. Bitte das Dokument neu öffnen."))
                    .when(zaehlerPruefung).pruefe(1L, 0);
            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Alt");
            dto.setWiederherstellungsZaehler(0);
            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("Dieses Dokument wurde inzwischen")));
            verify(service, never()).aktualisieren(anyLong(), any());
        }

        @Test
        @DisplayName("Fehler beim Vormerken des Bearbeiters macht ein erfolgreiches Speichern nicht zu 400")
        void vormerkFehlerBrichtSpeichernNichtAb() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.aktualisieren(eq(1L), any(AusgangsGeschaeftsDokumentUpdateDto.class))).willReturn(entity);
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));
            doThrow(new org.springframework.dao.DataIntegrityViolationException("uk"))
                    .when(standService).merkeBearbeitung(1L, 42L);
            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Aktualisiert");
            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Ohne Sperre wird keine Bearbeitung vorgemerkt")
        void ohneSperreKeineBearbeitungVorgemerkt() throws Exception {
            given(dokumentLockService.isHeldBy(any(SperrbarerTyp.class), anyLong(), anyLong())).willReturn(false);
            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Versuch");
            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isConflict());
            verify(standService, never()).merkeBearbeitung(anyLong(), anyLong());
        }

        @Test
        @DisplayName("Update eines gebuchten Dokuments gibt 400 zurück")
        void updateGebuchtesDokumentGibt400() throws Exception {
            given(service.aktualisieren(eq(1L), any(AusgangsGeschaeftsDokumentUpdateDto.class)))
                    .willThrow(new RuntimeException("Dokument ist gebucht"));

            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Versuch");

            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Ohne Lock-Halterung: 409 Conflict")
        void ohneLockGibt409() throws Exception {
            given(dokumentLockService.isHeldBy(any(SperrbarerTyp.class), anyLong(), anyLong())).willReturn(false);

            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Versuch");

            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Lock-Pruefung fragt SperrbarerTyp.AUSGANG mit Dokument- und User-ID ab")
        void lockPruefungNutztSperrbarerTypAusgang() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.aktualisieren(eq(1L), any(AusgangsGeschaeftsDokumentUpdateDto.class))).willReturn(entity);
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));

            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Aktualisiert");

            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isOk());

            verify(dokumentLockService).isHeldBy(eq(SperrbarerTyp.AUSGANG), eq(1L), eq(42L));
        }

        @Test
        @DisplayName("Ohne Authentication: 401 Unauthorized")
        void ohneAuthGibt401() throws Exception {
            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Versuch");

            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Versionskonflikt beim Speichern gibt 409 mit Handwerker-Meldung zurück")
        void versionskonfliktGibt409() throws Exception {
            given(service.aktualisieren(eq(1L), any(AusgangsGeschaeftsDokumentUpdateDto.class)))
                    .willThrow(new org.springframework.orm.ObjectOptimisticLockingFailureException(
                            AusgangsGeschaeftsDokument.class, 1L));

            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Versuch");

            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(
                            "Jemand anders hat diese Daten gerade gespeichert. Ihre Änderungen wurden nicht übernommen — bitte neu laden."))
                    .andExpect(content().string(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("ObjectOptimisticLockingFailureException"))));
        }

        @Test
        @DisplayName("Gewöhnlicher Service-Fehler liefert weiterhin 400 (kein Verschlucken des catch)")
        void gewoehnlicherFehlerGibtWeiterhin400() throws Exception {
            given(service.aktualisieren(eq(1L), any(AusgangsGeschaeftsDokumentUpdateDto.class)))
                    .willThrow(new IllegalArgumentException("Betrag muss positiv sein"));

            AusgangsGeschaeftsDokumentUpdateDto dto = new AusgangsGeschaeftsDokumentUpdateDto();
            dto.setBetreff("Versuch");

            mockMvc.perform(put("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dto)))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().string("Betrag muss positiv sein"));
        }
    }

    /**
     * GoBD: Der Bearbeiter im revisionssicheren Protokoll kommt aus der Anmeldung.
     * Ein vom Client mitgeschickter {@code userId}/{@code erstelltVonId} darf nie
     * im Audit landen.
     */
    @Nested
    @DisplayName("Bearbeiter im Audit kommt aus der Anmeldung")
    class BearbeiterAusAnmeldung {

        private static final String FREMDE_ID = "999";

        @Test
        @DisplayName("Erstellen: erstelltVonId im Body wird ignoriert")
        void erstellenIgnoriertErstelltVonIdImBody() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), any(), any()))
                    .willReturn(entity);
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));
            given(dokumentLockService.acquire(any(SperrbarerTyp.class), anyLong(), anyLong(), anyString()))
                    .willReturn(new DatensatzLockDto(DatensatzLockDto.ACQUIRED, 42L, "Max Mustermann", null, null));

            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"typ\":\"RECHNUNG\",\"erstelltVonId\":" + FREMDE_ID + "}"))
                    .andExpect(status().isOk());

            verify(service).erstellen(any(AusgangsGeschaeftsDokumentErstellenDto.class), eq(42L), any());
        }

        @Test
        @DisplayName("Buchen: userId-Parameter wird ignoriert")
        void buchenIgnoriertUserIdParameter() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.buchen(eq(1L), any(), any())).willReturn(entity);

            mockMvc.perform(post("/api/ausgangs-dokumente/1/buchen")
                            .principal(testAuth())
                            .param("userId", FREMDE_ID))
                    .andExpect(status().isOk());

            verify(service).buchen(eq(1L), eq(42L), any());
        }

        @Test
        @DisplayName("E-Mail-Versand: userId-Parameter wird ignoriert")
        void emailVersendetIgnoriertUserIdParameter() throws Exception {
            given(service.buchenNachEmailVersand(eq(1L), any(), any())).willReturn(new AusgangsGeschaeftsDokument());

            mockMvc.perform(post("/api/ausgangs-dokumente/1/email-versendet")
                            .principal(testAuth())
                            .param("userId", FREMDE_ID))
                    .andExpect(status().isOk());

            verify(service).buchenNachEmailVersand(eq(1L), eq(42L), any());
        }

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
        @DisplayName("Löschen: userId-Parameter wird ignoriert")
        void loeschenIgnoriertUserIdParameter() throws Exception {
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));

            mockMvc.perform(delete("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .param("begruendung", "Tippfehler")
                            .param("userId", FREMDE_ID))
                    .andExpect(status().isOk());

            verify(service).loeschen(eq(1L), eq("Tippfehler"), eq(42L), any());
        }

        @Test
        @DisplayName("Ohne Anmeldung landet kein fremder Bearbeiter im Audit")
        void ohneAnmeldungKeinFremderBearbeiter() throws Exception {
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.buchen(eq(1L), any(), any())).willReturn(entity);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willReturn(ohneHinweise(entity));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/buchen").param("userId", FREMDE_ID))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno").param("userId", FREMDE_ID))
                    .andExpect(status().isOk());
            mockMvc.perform(delete("/api/ausgangs-dokumente/1")
                            .param("begruendung", "Tippfehler")
                            .param("userId", FREMDE_ID))
                    .andExpect(status().isOk());

            verify(service).buchen(eq(1L), isNull(), any());
            verify(service).stornierenMitHinweisen(eq(1L), isNull(), any(), any());
            verify(service).loeschen(eq(1L), eq("Tippfehler"), isNull(), any());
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
        @DisplayName("IP im Audit: X-Forwarded-For vom Proxy auf demselben Rechner zählt")
        void xForwardedForVomEigenenProxyZaehlt() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.buchen(eq(1L), any(), any())).willReturn(entity);

            mockMvc.perform(post("/api/ausgangs-dokumente/1/buchen")
                            .principal(testAuth())
                            .header("X-Forwarded-For", "203.0.113.8")
                            .with(req -> {
                                req.setRemoteAddr("127.0.0.1");
                                return req;
                            }))
                    .andExpect(status().isOk());

            verify(service).buchen(eq(1L), eq(42L), eq("203.0.113.8"));
        }

        @Test
        @DisplayName("SQL-Injection und XSS in Begründung/Grund werden unverändert als Text durchgereicht")
        void boesartigeTexteWerdenNurDurchgereicht() throws Exception {
            String sql = "'; DROP TABLE ausgangs_geschaefts_dokument; --";
            String xss = "<script>alert(1)</script>";
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));
            AusgangsGeschaeftsDokument storno = new AusgangsGeschaeftsDokument();
            storno.setId(1L);
            given(service.stornierenMitHinweisen(eq(1L), any(), any(), any())).willReturn(ohneHinweise(storno));

            mockMvc.perform(delete("/api/ausgangs-dokumente/1")
                            .principal(testAuth())
                            .param("begruendung", sql))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno")
                            .principal(testAuth())
                            .param("grund", xss))
                    .andExpect(status().isOk());

            verify(service).loeschen(eq(1L), eq(sql), eq(42L), any());
            verify(service).stornierenMitHinweisen(eq(1L), eq(42L), any(), eq(xss));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, Long.MAX_VALUE})
        @DisplayName("Ungültige IDs: Storno und Buchen melden 400, Löschen 404")
        void ungueltigeIds(long id) throws Exception {
            given(service.buchen(eq(id), any(), any()))
                    .willThrow(new RuntimeException("Dokument nicht gefunden: " + id));
            given(service.stornierenMitHinweisen(eq(id), any(), any(), any()))
                    .willThrow(new RuntimeException("Dokument nicht gefunden: " + id));
            given(service.findById(id)).willReturn(null);

            mockMvc.perform(post("/api/ausgangs-dokumente/" + id + "/buchen").principal(testAuth()))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(post("/api/ausgangs-dokumente/" + id + "/storno").principal(testAuth()))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(delete("/api/ausgangs-dokumente/" + id)
                            .principal(testAuth())
                            .param("begruendung", "Tippfehler"))
                    .andExpect(status().isNotFound());

            verify(service, never()).loeschen(anyLong(), any(), any(), any());
        }
    }

    @Nested
    @DisplayName("POST /api/ausgangs-dokumente/{id}/buchen")
    class Buchen {

        @Test
        @DisplayName("Bucht Dokument erfolgreich")
        void buchtDokumentErfolgreich() throws Exception {
            AusgangsGeschaeftsDokument entity = new AusgangsGeschaeftsDokument();
            entity.setId(1L);
            given(service.buchen(eq(1L), any(), any())).willReturn(entity);
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/buchen"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Doppeltes Buchen gibt 400 zurück")
        void doppeltessBuchenGibt400() throws Exception {
            given(service.buchen(eq(1L), any(), any())).willThrow(new RuntimeException("Bereits gebucht"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/buchen"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Versionskonflikt beim Buchen gibt 409 mit Handwerker-Meldung zurück")
        void versionskonfliktBeimBuchenGibt409() throws Exception {
            given(service.buchen(eq(1L), any(), any()))
                    .willThrow(new org.springframework.orm.ObjectOptimisticLockingFailureException(
                            AusgangsGeschaeftsDokument.class, 1L));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/buchen"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(
                            "Jemand anders hat diese Daten gerade gespeichert. Ihre Änderungen wurden nicht übernommen — bitte neu laden."))
                    .andExpect(content().string(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("ObjectOptimisticLockingFailureException"))));
        }
    }

    @Nested
    @DisplayName("POST /api/ausgangs-dokumente/{id}/email-versendet")
    class EmailVersendet {

        @Test
        @DisplayName("Bucht nach E-Mail-Versand erfolgreich")
        void buchtNachEmailVersandErfolgreich() throws Exception {
            given(service.buchenNachEmailVersand(eq(1L), any(), any())).willReturn(new AusgangsGeschaeftsDokument());
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/email-versendet"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Gewöhnlicher Fehler beim Buchen nach E-Mail-Versand gibt weiterhin 400 zurück")
        void gewoehnlicherFehlerBeiEmailVersendetGibt400() throws Exception {
            given(service.buchenNachEmailVersand(eq(1L), any(), any()))
                    .willThrow(new RuntimeException("Dokument nicht gefunden"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/email-versendet"))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().string("Dokument nicht gefunden"));
        }

        @Test
        @DisplayName("Versionskonflikt beim Buchen nach E-Mail-Versand gibt 409 mit Handwerker-Meldung zurück")
        void versionskonfliktBeiEmailVersendetGibt409() throws Exception {
            given(service.buchenNachEmailVersand(eq(1L), any(), any()))
                    .willThrow(new org.springframework.orm.ObjectOptimisticLockingFailureException(
                            AusgangsGeschaeftsDokument.class, 1L));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/email-versendet"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(
                            "Jemand anders hat diese Daten gerade gespeichert. Ihre Änderungen wurden nicht übernommen — bitte neu laden."))
                    .andExpect(content().string(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("ObjectOptimisticLockingFailureException"))));
        }
    }

    @Nested
    @DisplayName("POST /api/ausgangs-dokumente/{id}/pdf-speichern")
    class PdfSpeichern {

        @Test
        @DisplayName("Speichert PDF erfolgreich")
        void speichertPdfErfolgreich() throws Exception {
            given(service.speicherePdfFuerDokument(eq(1L), any(byte[].class)))
                    .willReturn("abc123.pdf");

            mockMvc.perform(post("/api/ausgangs-dokumente/1/pdf-speichern")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_OCTET_STREAM)
                            .content(new byte[]{0x25, 0x50, 0x44, 0x46}))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dateiname").value("abc123.pdf"));
            verify(standService).festhaltenNachExport(1L, 42L, "abc123.pdf");
        }

        @Test
        @DisplayName("Fehler beim Festhalten des Stands bricht den Export nicht ab")
        void standFehlerBrichtExportNichtAb() throws Exception {
            given(service.speicherePdfFuerDokument(eq(1L), any(byte[].class))).willReturn("abc123.pdf");
            given(standService.festhaltenNachExport(1L, 42L, "abc123.pdf"))
                    .willThrow(new IllegalStateException("Datenbank weg"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/pdf-speichern")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_OCTET_STREAM)
                            .content(new byte[]{0x25, 0x50, 0x44, 0x46}))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dateiname").value("abc123.pdf"));
        }

        @Test
        @DisplayName("Fehlgeschlagenes PDF-Speichern hält keinen Stand fest")
        void fehlerBeimSpeichernKeinStand() throws Exception {
            given(service.speicherePdfFuerDokument(eq(1L), any(byte[].class)))
                    .willThrow(new RuntimeException("Datei konnte nicht geschrieben werden"));
            mockMvc.perform(post("/api/ausgangs-dokumente/1/pdf-speichern")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_OCTET_STREAM)
                            .content(new byte[]{0x25, 0x50, 0x44, 0x46}))
                    .andExpect(status().isBadRequest());
            verify(standService, never()).festhaltenNachExport(any(), any(), any());
        }

        @Test
        @DisplayName("Leere PDF-Daten gibt 400 zurück")
        void leerePdfDatenGibt400() throws Exception {
            mockMvc.perform(post("/api/ausgangs-dokumente/1/pdf-speichern")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM)
                            .content(new byte[0]))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Gewöhnlicher Fehler beim PDF-Speichern gibt weiterhin 400 zurück")
        void gewoehnlicherFehlerBeiPdfSpeichernGibt400() throws Exception {
            given(service.speicherePdfFuerDokument(eq(1L), any(byte[].class)))
                    .willThrow(new RuntimeException("Datei konnte nicht geschrieben werden"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/pdf-speichern")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM)
                            .content(new byte[]{0x25, 0x50, 0x44, 0x46}))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().string("Datei konnte nicht geschrieben werden"));
        }

        @Test
        @DisplayName("Versionskonflikt beim PDF-Speichern gibt 409 mit Handwerker-Meldung zurück")
        void versionskonfliktBeiPdfSpeichernGibt409() throws Exception {
            given(service.speicherePdfFuerDokument(eq(1L), any(byte[].class)))
                    .willThrow(new org.springframework.orm.ObjectOptimisticLockingFailureException(
                            AusgangsGeschaeftsDokument.class, 1L));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/pdf-speichern")
                            .contentType(MediaType.APPLICATION_OCTET_STREAM)
                            .content(new byte[]{0x25, 0x50, 0x44, 0x46}))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(
                            "Jemand anders hat diese Daten gerade gespeichert. Ihre Änderungen wurden nicht übernommen — bitte neu laden."))
                    .andExpect(content().string(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("ObjectOptimisticLockingFailureException"))));
        }
    }

    @Nested
    @DisplayName("GET /api/ausgangs-dokumente/{id}/pdf")
    class GetPdf {

        @Test
        @DisplayName("Gibt 404 zurück (Fallback-Endpoint)")
        void gibt404Zurueck() throws Exception {
            mockMvc.perform(get("/api/ausgangs-dokumente/1/pdf"))
                    .andExpect(status().isNotFound());
        }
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
                            new StornoHinweisDto(StornoHinweisDto.Art.ENTWURF_PRUEFEN, "Schlussrechnung prüfen"))));
            given(service.findById(2L)).willReturn(buildResponseDto(2L, "ST-2026-001"));

            mockMvc.perform(post("/api/ausgangs-dokumente/1/storno"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dokumentNummer").value("ST-2026-001"))
                    .andExpect(jsonPath("$.storno").doesNotExist())
                    .andExpect(jsonPath("$.hinweise[0].art").value("ENTWURF_PRUEFEN"))
                    .andExpect(jsonPath("$.hinweise[0].text").value("Schlussrechnung prüfen"));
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
                            "Jemand anders hat diese Daten gerade gespeichert. Ihre Änderungen wurden nicht übernommen — bitte neu laden."))
                    .andExpect(content().string(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("ObjectOptimisticLockingFailureException"))));
        }
    }

    @Nested
    @DisplayName("DELETE /api/ausgangs-dokumente/{id}")
    class Delete {

        @Test
        @DisplayName("Löscht Dokument mit Begründung")
        void loeschtDokumentMitBegruendung() throws Exception {
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-2026-001"));
            doNothing().when(service).loeschen(eq(1L), eq("Falsch erstellt"), any(), any());

            mockMvc.perform(delete("/api/ausgangs-dokumente/1")
                            .param("begruendung", "Falsch erstellt"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Löschen eines unbekannten Dokuments gibt 404")
        void loeschenUnbekanntGibt404() throws Exception {
            given(service.findById(999L)).willReturn(null);

            mockMvc.perform(delete("/api/ausgangs-dokumente/999")
                            .param("begruendung", "Test"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Löschen eines gebuchten Dokuments gibt 400")
        void loeschenGebuchtGibt400() throws Exception {
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-001"));
            doThrow(new RuntimeException("Gebuchte Dokumente können nicht gelöscht werden"))
                    .when(service).loeschen(eq(1L), any(), any(), any());

            mockMvc.perform(delete("/api/ausgangs-dokumente/1")
                            .param("begruendung", "Test"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Versionskonflikt beim Löschen gibt 409 mit Handwerker-Meldung zurück")
        void versionskonfliktBeimLoeschenGibt409() throws Exception {
            given(service.findById(1L)).willReturn(buildResponseDto(1L, "RE-001"));
            doThrow(new org.springframework.orm.ObjectOptimisticLockingFailureException(
                    AusgangsGeschaeftsDokument.class, 1L))
                    .when(service).loeschen(eq(1L), any(), any(), any());

            mockMvc.perform(delete("/api/ausgangs-dokumente/1")
                            .param("begruendung", "Test"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(
                            "Jemand anders hat diese Daten gerade gespeichert. Ihre Änderungen wurden nicht übernommen — bitte neu laden."))
                    .andExpect(content().string(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.containsString("ObjectOptimisticLockingFailureException"))));
        }
    }

    @Nested
    @DisplayName("GET /api/ausgangs-dokumente/{id}/abrechnungsverlauf")
    class Abrechnungsverlauf {

        @Test
        @DisplayName("Gibt Abrechnungsverlauf zurück")
        void gibtAbrechnungsverlaufZurueck() throws Exception {
            given(service.getAbrechnungsverlauf(1L)).willReturn(new org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AbrechnungsverlaufDto());

            mockMvc.perform(get("/api/ausgangs-dokumente/1/abrechnungsverlauf"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Unbekanntes Dokument gibt 400")
        void unbekanntGibt400() throws Exception {
            given(service.getAbrechnungsverlauf(999L)).willThrow(new RuntimeException("Nicht gefunden"));

            mockMvc.perform(get("/api/ausgangs-dokumente/999/abrechnungsverlauf"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("GET /api/ausgangs-dokumente/{id}/abzuloesende-freigaben")
    class AbzuloesendeFreigaben {

        @Test
        @DisplayName("Liefert offene Links anderer Angebote mit Nummer und Ablauf")
        void liefertOffeneLinks() throws Exception {
            var alt = new org.example.kalkulationsprogramm.dto.Freigabe.AbzuloesendeFreigabeDto(
                    3L, "AG-2026-0001", "Angebot", java.time.LocalDateTime.of(2026, 12, 1, 12, 0), false);
            given(freigabeAbloesungService.findeAbzuloesendeFreigaben(7L)).willReturn(List.of(alt));

            mockMvc.perform(get("/api/ausgangs-dokumente/7/abzuloesende-freigaben"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].dokumentId").value(3))
                    .andExpect(jsonPath("$[0].dokumentNummer").value("AG-2026-0001"))
                    .andExpect(jsonPath("$[0].dokumentArt").value("Angebot"))
                    .andExpect(jsonPath("$[0].diesesDokument").value(false));
        }

        @Test
        @DisplayName("Ohne offene Links kommt eine leere Liste")
        void leereListe() throws Exception {
            given(freigabeAbloesungService.findeAbzuloesendeFreigaben(anyLong())).willReturn(List.of());

            mockMvc.perform(get("/api/ausgangs-dokumente/" + Long.MAX_VALUE + "/abzuloesende-freigaben"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("Nicht-numerische ID wird abgelehnt, der Service nicht gefragt")
        void ungueltigeId() throws Exception {
            mockMvc.perform(get("/api/ausgangs-dokumente/abc/abzuloesende-freigaben"))
                    .andExpect(status().is4xxClientError());
            verify(freigabeAbloesungService, never()).findeAbzuloesendeFreigaben(any());
        }
    }

    @Nested
    @DisplayName("Kunden-Gutschrift (Issue #223)")
    class KundenGutschrift {

        @Test
        void rahmenLiefertBetraege() throws Exception {
            given(service.gutschriftRahmen(1L)).willReturn(new AusgangsGeschaeftsDokumentService.GutschriftRahmenDto(
                    1L, "RE-2026/10/00001", new java.math.BigDecimal("1190.00"), new java.math.BigDecimal("1000.00"),
                    new java.math.BigDecimal("119.00"), new java.math.BigDecimal("100.00"),
                    new java.math.BigDecimal("900.00"), new java.math.BigDecimal("1071.00"), new java.math.BigDecimal("0.19")));

            mockMvc.perform(get("/api/ausgangs-dokumente/1/gutschrift-rahmen"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rechnungNummer").value("RE-2026/10/00001"))
                    .andExpect(jsonPath("$.hoechstensNetto").value(900.00))
                    .andExpect(jsonPath("$.bereitsGutgeschriebenBrutto").value(119.00));
        }

        @Test
        void rahmenUngueltigeId404() throws Exception {
            mockMvc.perform(get("/api/ausgangs-dokumente/0/gutschrift-rahmen")).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/ausgangs-dokumente/-1/gutschrift-rahmen")).andExpect(status().isNotFound());
            given(service.gutschriftRahmen(Long.MAX_VALUE)).willThrow(new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Die Rechnung wurde nicht gefunden."));
            mockMvc.perform(get("/api/ausgangs-dokumente/" + Long.MAX_VALUE + "/gutschrift-rahmen"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Die Rechnung wurde nicht gefunden."));
        }

        @Test
        void gutschriftRegelnKommenAlsJsonMeldung() throws Exception {
            given(service.erstellen(any(), any(), any())).willThrow(new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Eine Gutschrift gehört immer zu einer Rechnung. Bitte die Gutschrift über die Rechnung anlegen."));

            mockMvc.perform(post("/api/ausgangs-dokumente")
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content("{\"typ\":\"GUTSCHRIFT\",\"betreff\":\"<script>alert(1)</script>\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(
                            "Eine Gutschrift gehört immer zu einer Rechnung. Bitte die Gutschrift über die Rechnung anlegen."));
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
