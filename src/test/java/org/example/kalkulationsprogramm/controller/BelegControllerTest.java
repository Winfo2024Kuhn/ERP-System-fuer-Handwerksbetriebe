package org.example.kalkulationsprogramm.controller;

import tools.jackson.databind.ObjectMapper;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.KassenbuchungService;
import org.example.kalkulationsprogramm.service.MwstRechnerService;
import org.example.kalkulationsprogramm.service.beleg.BelegAbfrage;
import org.example.kalkulationsprogramm.service.beleg.BelegBearbeitung;
import org.example.kalkulationsprogramm.service.beleg.BelegKassenbuch;
import org.example.kalkulationsprogramm.service.beleg.BelegSteuerberaterExport;
import org.example.kalkulationsprogramm.service.beleg.BelegUmbuchung;
import org.example.kalkulationsprogramm.service.beleg.BelegUpload;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.mockito.Answers;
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
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc-Tests fuer {@link BelegController} und {@link BelegBuchhaltungController}: Steuerberater-Export (#58),
 * Handy-Liste, Hochladen, Fehlerbodys ({@link BelegFehlerAntworten}) und 403 mit Meldung (#483). Die Rechteprüfung
 * in {@link BelegZugriff} läuft echt, nur Aufrufer und Rechte sind festgelegt. Auth-Mapping laeuft analog zu den
 * anderen Controller-Tests: {@code addFilters = false} + Auth-Token als
 * Request-Principal, damit Spring den {@link FrontendUserPrincipal}
 * aufloesen kann.
 */
@WebMvcTest({BelegController.class, BelegBuchhaltungController.class})
@AutoConfigureMockMvc(addFilters = false)
class BelegControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean(answers = Answers.CALLS_REAL_METHODS)
    private BelegZugriff zugriff;

    @MockitoBean private BelegUpload upload;
    @MockitoBean private BelegAbfrage abfrage;
    @MockitoBean private BelegBearbeitung bearbeitung;
    @MockitoBean private BelegMapper mapper;
    @MockitoBean private BelegKassenbuch kassenbuch;
    @MockitoBean private BelegSteuerberaterExport steuerberaterExport;
    @MockitoBean private BelegUmbuchung umbuchung;

    @MockitoBean
    private KassenbuchungService kassenbuchungService;

    @MockitoBean
    private MwstRechnerService mwstRechnerService;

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
            willReturn(caller).given(zugriff).aufrufer(any(), any());
            willReturn(true).given(zugriff).darfSehen(caller);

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

            given(steuerberaterExport.eintraege(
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
            willReturn(caller).given(zugriff).aufrufer(any(), any());
            willReturn(false).given(zugriff).darfSehen(caller);

            mockMvc.perform(get("/api/buchhaltung/steuerberater-export")
                            .param("von", "2026-04-01")
                            .param("bis", "2026-04-30")
                            .principal(testAuth()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Ohne Authentifizierung (kein Caller, kein Token) -> 403")
        void ohneAuth_liefert403() throws Exception {
            willReturn(null).given(zugriff).aufrufer(any(), any());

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
            willReturn(caller).given(zugriff).aufrufer(any(), any());
            willReturn(true).given(zugriff).darfSehen(caller);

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
            willReturn(caller).given(zugriff).aufrufer(any(), any());
            willReturn(true).given(zugriff).darfSehen(caller);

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
            willReturn(caller).given(zugriff).aufrufer(any(), any());
            willReturn(true).given(zugriff).darfSehen(caller);
            given(steuerberaterExport.eintraege(null, null)).willReturn(List.of());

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
            willReturn(caller).given(zugriff).aufrufer(eq("mob-token"), any());
            willReturn(true).given(zugriff).darfSehen(caller);

            BelegDto.Response b = BelegDto.Response.builder()
                    .id(7L)
                    .originalDateiname("Scan_Max_Mustermann.pdf")
                    .status("ERFASST")
                    .kiAnalyseStatus("DONE")
                    .aufteilungsModus("TEILWEISE")
                    .lieferantName("Max Mustermann GmbH")
                    .build();
            given(abfrage.letzteEigeneUploads(caller)).willReturn(List.of(b));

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
            willReturn(null).given(zugriff).aufrufer(eq("falsch"), any());

            mockMvc.perform(get("/api/buchhaltung/mobile/belege")
                            .param("token", "falsch"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Aufrufer ohne darfSehen -> 403 (Read-only-Konten ausgeschlossen)")
        void ohneBerechtigung_liefert403() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(99L);
            willReturn(caller).given(zugriff).aufrufer(eq("mob-token"), any());
            willReturn(false).given(zugriff).darfSehen(caller);

            mockMvc.perform(get("/api/buchhaltung/mobile/belege")
                            .param("token", "mob-token"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("POST /api/buchhaltung/belege und /mobile/belege (Hochladen)")
    class Hochladen {

        @Test
        @DisplayName("Unerwarteter Fehler → 500 mit verständlicher Meldung, am PC und am Handy")
        void fehlerMeldung() throws Exception {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(42L);
            willReturn(caller).given(zugriff).aufrufer(any(), any());
            willReturn(true).given(zugriff).darfScannen(caller);
            given(upload.hochladen(any(), any(), any(), any())).willThrow(new IllegalStateException("Platte voll"));
            org.springframework.mock.web.MockMultipartFile datei = new org.springframework.mock.web.MockMultipartFile(
                    "datei", "quittung.pdf", "application/pdf", new byte[] {1, 2, 3});

            for (String pfad : new String[] {"/api/buchhaltung/belege", "/api/buchhaltung/mobile/belege"}) {
                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(pfad)
                                .file(datei).param("token", "abc").principal(testAuth()))
                        .andExpect(status().isInternalServerError())
                        .andExpect(jsonPath("$.message")
                                .value("Der Beleg konnte nicht hochgeladen werden. Bitte noch einmal versuchen."));
            }
        }

        @Test
        @DisplayName("Ohne Anmeldung → 401 mit Meldung, ungültige Datei → 400 mit der Meldung des Dienstes")
        void ohneAnmeldungUndUngueltigeDatei() throws Exception {
            willReturn(null).given(zugriff).aufrufer(any(), any());
            org.springframework.mock.web.MockMultipartFile datei = new org.springframework.mock.web.MockMultipartFile(
                    "datei", "quittung.pdf", "application/pdf", new byte[] {1, 2, 3});
            mockMvc.perform(multipart("/api/buchhaltung/belege").file(datei))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Nicht angemeldet"));

            Mitarbeiter caller = angemeldet(true, true);
            given(upload.hochladen(any(), any(), any(), eq(caller)))
                    .willThrow(new IllegalArgumentException("Dateityp nicht erlaubt"));
            mockMvc.perform(multipart("/api/buchhaltung/belege").file(datei).principal(testAuth()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Dateityp nicht erlaubt"));
        }

        @Test
        @DisplayName("Ohne Scan-Recht → 403 mit Meldung")
        void ohneScanRecht() throws Exception {
            angemeldet(true, false);
            org.springframework.mock.web.MockMultipartFile datei = new org.springframework.mock.web.MockMultipartFile(
                    "datei", "quittung.pdf", "application/pdf", new byte[] {1, 2, 3});
            mockMvc.perform(multipart("/api/buchhaltung/mobile/belege").file(datei).param("token", "abc"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("Keine Berechtigung zum Scannen von Belegen"));
        }
    }

    /** Fester Aufrufer mit den angegebenen Rechten (Abteilungsrechte für Belege). */
    private Mitarbeiter angemeldet(boolean sehen, boolean scannen) {
        Mitarbeiter caller = new Mitarbeiter();
        caller.setId(42L);
        caller.setVorname("Max");
        caller.setNachname("Mustermann");
        willReturn(caller).given(zugriff).aufrufer(any(), any());
        willReturn(sehen).given(zugriff).darfSehen(caller);
        willReturn(scannen).given(zugriff).darfScannen(caller);
        return caller;
    }

    /**
     * Fehlerantworten der schreibenden Endpunkte: Statuscodes und Inhalte, auf die sich die Oberflächen verlassen
     * (Meldung, Hinweis bei gesperrtem Kassenbuch, Saldo bei Unterdeckung).
     */
    @Nested
    @DisplayName("Ändern, Verwerfen, Umbuchung: Antworten")
    class Fehlerantworten {

        private static final String AENDERUNG = "{\"beschreibung\":\"Schrauben\"}";

        @Test
        @DisplayName("PUT: gefunden → 200, fehlt → 404, ungültig → 400 mit Meldung")
        void aendern() throws Exception {
            Mitarbeiter caller = angemeldet(true, true);
            given(bearbeitung.aendern(eq(5L), any(), eq(caller)))
                    .willReturn(BelegDto.Response.builder().id(5L).build());
            mockMvc.perform(put("/api/buchhaltung/belege/5").contentType(APPLICATION_JSON).content(AENDERUNG)
                            .principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(5));

            mockMvc.perform(put("/api/buchhaltung/belege/6").contentType(APPLICATION_JSON).content(AENDERUNG)
                            .principal(testAuth()))
                    .andExpect(status().isNotFound());

            given(bearbeitung.aendern(eq(7L), any(), eq(caller)))
                    .willThrow(new IllegalArgumentException("Zahlungsstatus muss BEZAHLT oder OFFEN sein."));
            mockMvc.perform(put("/api/buchhaltung/belege/7").contentType(APPLICATION_JSON).content(AENDERUNG)
                            .principal(testAuth()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Zahlungsstatus muss BEZAHLT oder OFFEN sein."));
        }

        @Test
        @DisplayName("PUT: Übernahme steht in der Antwort; Sperre am Lieferanten-Dokument → 409 ohne Kassen-Saldo")
        void uebernahmeUndSperre() throws Exception {
            Mitarbeiter caller = angemeldet(true, true);
            given(bearbeitung.aendern(eq(5L), any(), eq(caller)))
                    .willReturn(BelegDto.Response.builder().id(5L).uebernahme("OFFENE_POSTEN").build());
            mockMvc.perform(put("/api/buchhaltung/belege/5").contentType(APPLICATION_JSON)
                            .content("{\"lieferantId\":3,\"dokumentTyp\":\"RECHNUNG\",\"zahlungsstatus\":\"OFFEN\"}")
                            .principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.uebernahme").value("OFFENE_POSTEN"));

            given(bearbeitung.aendern(eq(6L), any(), eq(caller))).willThrow(
                    new org.springframework.web.server.ResponseStatusException(
                            org.springframework.http.HttpStatus.CONFLICT, "Die Rechnung ist schon genehmigt."));
            mockMvc.perform(put("/api/buchhaltung/belege/6").contentType(APPLICATION_JSON)
                            .content("{\"lieferantId\":0}").principal(testAuth()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Die Rechnung ist schon genehmigt."))
                    .andExpect(jsonPath("$.projizierterSaldo").doesNotExist());
        }

        @Test
        @DisplayName("PUT: festgeschrieben → 409 mit Hinweis, Kasse zu leer → 409 mit Saldo und Mindestbestand")
        void aendernKonflikte() throws Exception {
            Mitarbeiter caller = angemeldet(true, true);
            given(bearbeitung.aendern(eq(8L), any(), eq(caller))).willThrow(
                    new org.example.kalkulationsprogramm.service.KassenbuchGesperrtException("Festgeschrieben", "Storniere ihn"));
            mockMvc.perform(put("/api/buchhaltung/belege/8").contentType(APPLICATION_JSON).content(AENDERUNG)
                            .principal(testAuth()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Festgeschrieben"))
                    .andExpect(jsonPath("$.hinweis").value("Storniere ihn"));

            given(bearbeitung.aendern(eq(9L), any(), eq(caller))).willThrow(
                    new org.example.kalkulationsprogramm.service.KasseUnterdeckungException(
                            new BigDecimal("-5.00"), new BigDecimal("0.00")));
            mockMvc.perform(put("/api/buchhaltung/belege/9").contentType(APPLICATION_JSON).content(AENDERUNG)
                            .principal(testAuth()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").exists())
                    .andExpect(jsonPath("$.projizierterSaldo").value(-5.00))
                    .andExpect(jsonPath("$.mindestbestand").value(0.00));
        }

        @Test
        @DisplayName("DELETE: verworfen → 204, fehlt → 404, festgeschrieben → 409, zu lange Begründung → 400")
        void verwerfen() throws Exception {
            Mitarbeiter caller = angemeldet(true, true);
            given(bearbeitung.verwerfen(5L, "Doppelt", caller)).willReturn(true);
            mockMvc.perform(delete("/api/buchhaltung/belege/5").param("grund", "Doppelt").principal(testAuth()))
                    .andExpect(status().isNoContent());
            mockMvc.perform(delete("/api/buchhaltung/belege/6").principal(testAuth()))
                    .andExpect(status().isNotFound());
            given(bearbeitung.verwerfen(eq(7L), any(), eq(caller))).willThrow(
                    new org.example.kalkulationsprogramm.service.KassenbuchGesperrtException("Festgeschrieben", null));
            mockMvc.perform(delete("/api/buchhaltung/belege/7").principal(testAuth()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Festgeschrieben"))
                    .andExpect(jsonPath("$.hinweis").doesNotExist());
            given(bearbeitung.verwerfen(eq(8L), any(), eq(caller)))
                    .willThrow(new IllegalArgumentException("Begründung zu lang (max. 500 Zeichen)"));
            mockMvc.perform(delete("/api/buchhaltung/belege/8").principal(testAuth()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Begründung zu lang (max. 500 Zeichen)"));
        }

        @Test
        @DisplayName("Umbuchung: Bank → bisheriger Dienst, unerwarteter Fehler → 500 mit Meldung")
        void umbuchung() throws Exception {
            angemeldet(true, true);
            org.example.kalkulationsprogramm.domain.Beleg beleg = new org.example.kalkulationsprogramm.domain.Beleg();
            beleg.setId(3L);
            given(umbuchung.anlegen(any(), any())).willReturn(beleg);
            given(mapper.toDto(beleg)).willReturn(BelegDto.Response.builder().id(3L).build());
            String bank = "{\"belegKategorie\":\"BANK\",\"betragBrutto\":10,\"belegDatum\":\"2026-04-01\"}";
            mockMvc.perform(post("/api/buchhaltung/umbuchungen").contentType(APPLICATION_JSON).content(bank)
                            .principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(3));

            given(umbuchung.anlegen(any(), any())).willThrow(new IllegalStateException("DB weg"));
            mockMvc.perform(post("/api/buchhaltung/umbuchungen").contentType(APPLICATION_JSON).content(bank)
                            .principal(testAuth()))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.message").value("Anlegen fehlgeschlagen"));
        }

        @Test
        @DisplayName("MwSt-Rechner ohne Inhalt → 400 mit Meldung")
        void mwstRechnerOhneInhalt() throws Exception {
            angemeldet(true, false);
            mockMvc.perform(post("/api/buchhaltung/mwst-rechner").principal(testAuth()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Request-Body fehlt"));
        }

        @Test
        @DisplayName("Positionsauswahl (PC und Handy): ungültig → 400 mit Meldung, festgeschrieben → 409 mit Hinweis")
        void positionsauswahl() throws Exception {
            angemeldet(true, true);
            String auswahl = "{\"firmaPositionIds\":[1,2]}";
            given(bearbeitung.setzePositionsAuswahl(eq(5L), any()))
                    .willThrow(new IllegalArgumentException("Position gehört nicht zum Beleg"));
            mockMvc.perform(put("/api/buchhaltung/belege/5/positionen").contentType(APPLICATION_JSON).content(auswahl)
                            .principal(testAuth()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Position gehört nicht zum Beleg"));

            given(bearbeitung.setzePositionsAuswahl(eq(6L), any())).willThrow(
                    new org.example.kalkulationsprogramm.service.KassenbuchGesperrtException("Festgeschrieben", "Storniere ihn"));
            mockMvc.perform(put("/api/buchhaltung/belege/6/positionen").contentType(APPLICATION_JSON).content(auswahl)
                            .principal(testAuth()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Festgeschrieben"))
                    .andExpect(jsonPath("$.hinweis").value("Storniere ihn"));
            mockMvc.perform(put("/api/buchhaltung/mobile/belege/6/positionen").contentType(APPLICATION_JSON)
                            .content(auswahl))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.hinweis").value("Storniere ihn"));
        }

        @Test
        @DisplayName("Keine Zahl als ID → 400 wie bisher von Spring, ohne Meldung aus der Ausnahme")
        void idKeineZahl() throws Exception {
            angemeldet(true, true);
            mockMvc.perform(get("/api/buchhaltung/belege/abc").principal(testAuth()))
                    .andExpect(status().isBadRequest())
                    .andExpect(result -> org.assertj.core.api.Assertions.assertThat(result.getResolvedException())
                            .isInstanceOf(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(""));
        }

        @Test
        @DisplayName("Lesende Endpunkte machen aus einer unerwarteten IllegalArgumentException kein 400")
        void lesendKeinEingabefehler() {
            angemeldet(true, false);
            given(abfrage.beleg(5L)).willThrow(new IllegalArgumentException("unerwartet"));
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                            mockMvc.perform(get("/api/buchhaltung/belege/5").principal(testAuth())))
                    .hasRootCauseInstanceOf(IllegalArgumentException.class);
            given(kassenbuch.kassenbuch(any(), any())).willThrow(new IllegalArgumentException("unerwartet"));
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                            mockMvc.perform(get("/api/buchhaltung/kassenbuch").principal(testAuth())))
                    .hasRootCauseInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Detail: fehlt → 404, Kassenbuch: Antwort des Dienstes")
        void detailUndKassenbuch() throws Exception {
            angemeldet(true, false);
            mockMvc.perform(get("/api/buchhaltung/belege/5").principal(testAuth()))
                    .andExpect(status().isNotFound());
            mockMvc.perform(get("/api/buchhaltung/belege/5/datei").principal(testAuth()))
                    .andExpect(status().isNotFound());
            given(kassenbuch.kassenbuch(LocalDate.of(2026, 4, 1), null))
                    .willReturn(BelegDto.KassenbuchResponse.builder().offeneBewegungen(2).build());
            mockMvc.perform(get("/api/buchhaltung/kassenbuch").param("von", "2026-04-01").principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.offeneBewegungen").value(2));
        }
    }

    /**
     * Issue #483: Fehlt das Recht, sagt der Server, woran es liegt, statt eine leere 403-Antwort zu schicken.
     * Der Statuscode bleibt 403.
     */
    @Nested
    @DisplayName("403 mit Meldung")
    class OhneRechtMitMeldung {

        private static final String KEIN_LESERECHT = "Für Belege fehlt die Berechtigung.";
        private static final String KEIN_SCHREIBRECHT =
                "Zum Erfassen und Bearbeiten von Belegen fehlt die Berechtigung.";

        @Test
        @DisplayName("Lesende Endpunkte ohne Leserecht")
        void ohneLeserecht() throws Exception {
            angemeldet(false, false);
            for (String pfad : new String[] {"/api/buchhaltung/belege/5", "/api/buchhaltung/belege/5/datei",
                    "/api/buchhaltung/kassenbuch", "/api/buchhaltung/steuerberater-export",
                    "/api/buchhaltung/mobile/belege", "/api/buchhaltung/mobile/belege/5"}) {
                mockMvc.perform(get(pfad).param("token", "abc").principal(testAuth()))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.message").value(KEIN_LESERECHT));
            }
            mockMvc.perform(post("/api/buchhaltung/mwst-rechner").contentType(APPLICATION_JSON).content("{}")
                            .principal(testAuth()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(KEIN_LESERECHT));
        }

        @Test
        @DisplayName("Schreibende Endpunkte ohne Scan-Recht")
        void ohneSchreibrecht() throws Exception {
            angemeldet(true, false);
            mockMvc.perform(put("/api/buchhaltung/belege/5").contentType(APPLICATION_JSON).content("{}")
                            .principal(testAuth()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(KEIN_SCHREIBRECHT));
            mockMvc.perform(delete("/api/buchhaltung/belege/5").principal(testAuth()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(KEIN_SCHREIBRECHT));
            mockMvc.perform(put("/api/buchhaltung/mobile/belege/5/positionen").contentType(APPLICATION_JSON)
                            .content("{\"firmaPositionIds\":[1]}").param("token", "abc"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(KEIN_SCHREIBRECHT));
            mockMvc.perform(post("/api/buchhaltung/umbuchungen").contentType(APPLICATION_JSON)
                            .content("{\"belegKategorie\":\"BANK\"}").principal(testAuth()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(KEIN_SCHREIBRECHT));
        }

        @Test
        @DisplayName("Ohne Anmeldung: schreibende Endpunkte 403 mit Meldung (wie bisher 403)")
        void ohneAnmeldung() throws Exception {
            willReturn(null).given(zugriff).aufrufer(any(), any());
            mockMvc.perform(put("/api/buchhaltung/belege/5").contentType(APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(KEIN_SCHREIBRECHT));
        }
    }
}
