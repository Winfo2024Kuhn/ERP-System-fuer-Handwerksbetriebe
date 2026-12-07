package org.example.kalkulationsprogramm.controller;

import tools.jackson.databind.ObjectMapper;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.service.BelegService;
import org.example.kalkulationsprogramm.service.MwstRechnerService;
import org.example.kalkulationsprogramm.service.beleg.BelegListe;
import org.example.kalkulationsprogramm.dto.Seite;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc-Tests fuer {@link BelegController} — Fokus liegt auf dem neuen
 * Steuerberater-Export-Endpoint aus Issue #58 (Happy-Path, Auth-Fehlerfall
 * und Validierung des Datumsbereichs). Auth-Mapping laeuft analog zu den
 * anderen Controller-Tests: {@code addFilters = false} + Auth-Token als
 * Request-Principal, damit Spring den {@link FrontendUserPrincipal}
 * aufloesen kann.
 */
@WebMvcTest(BelegController.class)
@AutoConfigureMockMvc(addFilters = false)
class BelegControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private BelegService belegService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.KassenbuchungService kassenbuchungService;

    @MockitoBean
    private MwstRechnerService mwstRechnerService;

    @MockitoBean
    private BelegListe belegListe;

    private UsernamePasswordAuthenticationToken testAuth() {
        FrontendUserPrincipal principal = new FrontendUserPrincipal(
                42L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.ADMIN));
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("GET /api/buchhaltung/steuerberater-export")
    class SteuerberaterExport {

        @Test
        @DisplayName("Happy-Path: Liefert Eintraege mit Firma-Anteilen bei TEILWEISE")
        void happyPath_lieferEintraege() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(42L);
            given(belegService.findCaller(any(), any())).willReturn(caller);
            given(belegService.darfSehen(caller)).willReturn(true);

            BelegDto.SteuerberaterExportEntry vollstaendig = BelegDto.SteuerberaterExportEntry.builder()
                    .belegId(1L)
                    .belegDatum(LocalDate.of(2026, 4, 3))
                    .belegNummer("RE-2026-001")
                    .lieferantName("Max Mustermann GmbH")
                    .belegKategorie("KASSE_AUSGABE")
                    .betragNetto(new BigDecimal("100.00"))
                    .betragBrutto(new BigDecimal("119.00"))
                    .betragMwst(new BigDecimal("19.00"))
                    .aufteilungsModus("VOLLSTAENDIG")
                    .build();

            BelegDto.SteuerberaterExportEntry teilweise = BelegDto.SteuerberaterExportEntry.builder()
                    .belegId(2L)
                    .belegDatum(LocalDate.of(2026, 4, 10))
                    .belegNummer("BON-2026-007")
                    .lieferantName("Max Mustermann GmbH")
                    .belegKategorie("KASSE_AUSGABE")
                    // bei TEILWEISE: nur die Firma-Anteile
                    .betragNetto(new BigDecimal("25.21"))
                    .betragBrutto(new BigDecimal("30.00"))
                    .betragMwst(new BigDecimal("4.79"))
                    .aufteilungsModus("TEILWEISE")
                    .gesamtBruttoOriginal(new BigDecimal("178.50"))
                    .anzahlPositionenGesamt(10)
                    .anzahlPositionenFirma(1)
                    .positionenHinweis("Schrauben Edelstahl")
                    .build();

            given(belegService.listeFuerSteuerberaterExport(
                    eq(LocalDate.of(2026, 4, 1)),
                    eq(LocalDate.of(2026, 4, 30))))
                    .willReturn(List.of(vollstaendig, teilweise));

            mockMvc.perform(get("/api/buchhaltung/steuerberater-export")
                            .param("von", "2026-04-01")
                            .param("bis", "2026-04-30")
                            .principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].belegNummer").value("RE-2026-001"))
                    .andExpect(jsonPath("$[0].aufteilungsModus").value("VOLLSTAENDIG"))
                    .andExpect(jsonPath("$[0].betragBrutto").value(119.00))
                    .andExpect(jsonPath("$[1].belegNummer").value("BON-2026-007"))
                    .andExpect(jsonPath("$[1].aufteilungsModus").value("TEILWEISE"))
                    // Firma-Anteil, NICHT die Gesamt-Belegsumme
                    .andExpect(jsonPath("$[1].betragBrutto").value(30.00))
                    .andExpect(jsonPath("$[1].gesamtBruttoOriginal").value(178.50))
                    .andExpect(jsonPath("$[1].anzahlPositionenFirma").value(1))
                    .andExpect(jsonPath("$[1].anzahlPositionenGesamt").value(10))
                    .andExpect(jsonPath("$[1].positionenHinweis").value("Schrauben Edelstahl"));
        }

        @Test
        @DisplayName("Ohne Berechtigung darfSehen -> 403")
        void ohneSichtBerechtigung_liefert403() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(42L);
            given(belegService.findCaller(any(), any())).willReturn(caller);
            given(belegService.darfSehen(caller)).willReturn(false);

            mockMvc.perform(get("/api/buchhaltung/steuerberater-export")
                            .param("von", "2026-04-01")
                            .param("bis", "2026-04-30")
                            .principal(testAuth()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Ohne Authentifizierung (kein Caller, kein Token) -> 403")
        void ohneAuth_liefert403() throws Exception {
            given(belegService.findCaller(any(), any())).willReturn(null);

            mockMvc.perform(get("/api/buchhaltung/steuerberater-export")
                            .param("von", "2026-04-01")
                            .param("bis", "2026-04-30"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("bis vor von -> 400 Bad Request")
        void bisVorVon_liefert400() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(42L);
            given(belegService.findCaller(any(), any())).willReturn(caller);
            given(belegService.darfSehen(caller)).willReturn(true);

            mockMvc.perform(get("/api/buchhaltung/steuerberater-export")
                            .param("von", "2026-04-30")
                            .param("bis", "2026-04-01")
                            .principal(testAuth()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Ungueltiges Datum -> 400 (kein silent-fallback auf 'alles')")
        void ungueltigesDatum_liefert400() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(42L);
            given(belegService.findCaller(any(), any())).willReturn(caller);
            given(belegService.darfSehen(caller)).willReturn(true);

            mockMvc.perform(get("/api/buchhaltung/steuerberater-export")
                            .param("von", "heute")
                            .param("bis", "2026-04-30")
                            .principal(testAuth()))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(get("/api/buchhaltung/steuerberater-export")
                            .param("von", "2026-04-01")
                            .param("bis", "morgen")
                            .principal(testAuth()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Ohne Datumsparameter laeuft trotzdem durch (Service kriegt null/null)")
        void ohneDatum_liefertLeereListe() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(42L);
            given(belegService.findCaller(any(), any())).willReturn(caller);
            given(belegService.darfSehen(caller)).willReturn(true);
            given(belegService.listeFuerSteuerberaterExport(null, null)).willReturn(List.of());

            mockMvc.perform(get("/api/buchhaltung/steuerberater-export")
                            .principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isArray());
        }
    }

    /**
     * Mobile-Liste der zuletzt vom Aufrufer hochgeladenen Belege.
     * Bug-Szenario: ohne diesen Endpoint sieht der Buchhalter am Handy
     * nach App-Wechsel/Reload "0 in Queue / 0 Hochgeladen / 0 Fehler",
     * obwohl die Belege auf dem Server liegen.
     */
    @Nested
    @DisplayName("GET /api/buchhaltung/mobile/belege")
    class MobileBelegeListe {

        @Test
        @DisplayName("Happy-Path: Liefert die letzten Belege des aufrufenden Mitarbeiters")
        void liefertEigeneBelege() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(42L);
            given(belegService.findCaller(eq("mob-token"), any())).willReturn(caller);
            given(belegService.darfSehen(caller)).willReturn(true);

            BelegDto.Response b = BelegDto.Response.builder()
                    .id(7L)
                    .originalDateiname("Scan_Max_Mustermann.pdf")
                    .status("ERFASST")
                    .kiAnalyseStatus("DONE")
                    .aufteilungsModus("TEILWEISE")
                    .lieferantName("Max Mustermann GmbH")
                    .build();
            given(belegService.listBelegeFuerMobile(caller)).willReturn(List.of(b));

            mockMvc.perform(get("/api/buchhaltung/mobile/belege")
                            .param("token", "mob-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(7))
                    .andExpect(jsonPath("$[0].originalDateiname").value("Scan_Max_Mustermann.pdf"))
                    .andExpect(jsonPath("$[0].aufteilungsModus").value("TEILWEISE"));
        }

        @Test
        @DisplayName("Unbekannter Token -> 403 (Token-only-Endpoint, kein silent-Empty)")
        void unbekannterToken_liefert403() throws Exception {
            given(belegService.findCaller(eq("falsch"), any())).willReturn(null);

            mockMvc.perform(get("/api/buchhaltung/mobile/belege")
                            .param("token", "falsch"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Aufrufer ohne darfSehen -> 403 (Read-only-Konten ausgeschlossen)")
        void ohneBerechtigung_liefert403() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(99L);
            given(belegService.findCaller(eq("mob-token"), any())).willReturn(caller);
            given(belegService.darfSehen(caller)).willReturn(false);

            mockMvc.perform(get("/api/buchhaltung/mobile/belege")
                            .param("token", "mob-token"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("GET /api/buchhaltung/belege (seitenweise) und /belege/anzahl-eingang")
    class BelegeSeitenweise {

        private Mitarbeiter darfSehen() {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(42L);
            given(belegService.findCaller(any(), any())).willReturn(caller);
            given(belegService.darfSehen(caller)).willReturn(true);
            return caller;
        }

        @Test
        @DisplayName("Standardwerte alle/leer/0/50, Antwort im Seiten-Format")
        void standardwerte() throws Exception {
            darfSehen();
            BelegDto.Response b = BelegDto.Response.builder().id(7L).belegNummer("RE-1")
                    .lieferantName("Max Mustermann GmbH").build();
            given(belegListe.seite("alle", null, 0, 50)).willReturn(new Seite<>(List.of(b), 51, 0, 50));

            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.eintraege[0].id").value(7))
                    .andExpect(jsonPath("$.eintraege[0].lieferantName").value("Max Mustermann GmbH"))
                    .andExpect(jsonPath("$.gesamt").value(51))
                    .andExpect(jsonPath("$.seite").value(0))
                    .andExpect(jsonPath("$.seitenGroesse").value(50));
        }

        @Test
        @DisplayName("Ansicht, Suche und Seite werden durchgereicht; Grenzwerte begrenzt der Dienst")
        void parameter() throws Exception {
            darfSehen();
            given(belegListe.seite("eingang", "<script>alert(1)</script>", -1, 100_000))
                    .willReturn(new Seite<>(List.of(), 0, 0, 100));
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth())
                            .param("ansicht", "eingang").param("suche", "<script>alert(1)</script>")
                            .param("seite", "-1").param("groesse", "100000"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.seitenGroesse").value(100));

            given(belegListe.seite("alle", "'; DROP TABLE beleg; --", 0, 50))
                    .willReturn(new Seite<>(List.of(), 0, 0, 50));
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth())
                            .param("suche", "'; DROP TABLE beleg; --"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.gesamt").value(0));
        }

        @Test
        @DisplayName("Unbekannte Ansicht und zu lange Suche → 400 mit Meldung")
        void fehlerMeldungen() throws Exception {
            darfSehen();
            given(belegListe.seite(eq("kasse"), any(), anyInt(), anyInt()))
                    .willThrow(new IllegalArgumentException("Unbekannte Ansicht. Erlaubt sind eingang und alle."));
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth()).param("ansicht", "kasse"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Unbekannte Ansicht. Erlaubt sind eingang und alle."));

            given(belegListe.seite(eq("alle"), eq("x".repeat(101)), anyInt(), anyInt()))
                    .willThrow(new IllegalArgumentException("Der Suchbegriff ist zu lang (höchstens 100 Zeichen)."));
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth()).param("suche", "x".repeat(101)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Der Suchbegriff ist zu lang (höchstens 100 Zeichen)."));

            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth()).param("seite", "eins"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Ohne Beleg-Recht oder ohne Aufrufer → 403, Liste wird nicht abgefragt")
        void ohneRecht() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(99L);
            given(belegService.findCaller(any(), any())).willReturn(caller);
            given(belegService.darfSehen(caller)).willReturn(false);
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/buchhaltung/belege/anzahl-eingang").principal(testAuth()))
                    .andExpect(status().isForbidden());

            given(belegService.findCaller(any(), any())).willReturn(null);
            mockMvc.perform(get("/api/buchhaltung/belege")).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/buchhaltung/belege/anzahl-eingang")).andExpect(status().isForbidden());
            verifyNoInteractions(belegListe);
        }

        @Test
        @DisplayName("anzahl-eingang liefert {anzahl} und kollidiert nicht mit /belege/{id}")
        void anzahlEingang() throws Exception {
            darfSehen();
            given(belegListe.anzahlEingang()).willReturn(12L);
            mockMvc.perform(get("/api/buchhaltung/belege/anzahl-eingang").principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.anzahl").value(12));
            verify(belegService, never()).getBeleg(any());

            given(belegService.getBeleg(5L)).willReturn(BelegDto.Response.builder().id(5L).build());
            mockMvc.perform(get("/api/buchhaltung/belege/5").principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(5));
        }
    }
}
