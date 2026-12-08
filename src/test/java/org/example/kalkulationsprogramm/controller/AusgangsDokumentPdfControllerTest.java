package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.AutoMahnVersandService;
import org.example.kalkulationsprogramm.service.dokumentstand.DokumentStandService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** PDF-Endpunkte der Ausgangsdokumente ({@link AusgangsDokumentPdfController}, Issue #438). */
@WebMvcTest(AusgangsDokumentPdfController.class)
@AutoConfigureMockMvc(addFilters = false)
class AusgangsDokumentPdfControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AusgangsGeschaeftsDokumentService service;

    @MockitoBean
    private AutoMahnVersandService autoMahnVersandService;

    @MockitoBean
    private DokumentStandService standService;

    /** Auth-Token als Request-Principal (MockMvc ohne Filter, siehe AusgangsGeschaeftsDokumentControllerTest). */
    private UsernamePasswordAuthenticationToken testAuth() {
        FrontendUserPrincipal principal = new FrontendUserPrincipal(
                42L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.ADMIN));
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    @Nested
    @DisplayName("GET /api/ausgangs-dokumente/{id}/mahnung-vorschau")
    class MahnungVorschau {

        @Test
        @DisplayName("Liefert die Vorschau-PDF inline")
        void liefertPdfInline() throws Exception {
            byte[] pdf = {0x25, 0x50, 0x44, 0x46};
            given(autoMahnVersandService.generiereVorschauPdfFuerAusgangsRechnung(7L, Mahnstufe.ZAHLUNGSERINNERUNG))
                    .willReturn(pdf);

            mockMvc.perform(get("/api/ausgangs-dokumente/7/mahnung-vorschau").param("stufe", "ZAHLUNGSERINNERUNG"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                    .andExpect(header().string("Content-Disposition", "inline; filename=mahn-vorschau-7.pdf"))
                    .andExpect(content().bytes(pdf));
        }

        @Test
        @DisplayName("Unbekanntes Dokument gibt 404")
        void unbekanntGibt404() throws Exception {
            given(autoMahnVersandService.generiereVorschauPdfFuerAusgangsRechnung(anyLong(), any()))
                    .willThrow(new IllegalArgumentException("Dokument nicht gefunden"));

            mockMvc.perform(get("/api/ausgangs-dokumente/999/mahnung-vorschau").param("stufe", "ERSTE_MAHNUNG"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Unbekannte Mahnstufe (auch SQL-Injection) gibt 400 und rendert nichts")
        void ungueltigeStufeGibt400() throws Exception {
            mockMvc.perform(get("/api/ausgangs-dokumente/7/mahnung-vorschau")
                            .param("stufe", "'; DROP TABLE ausgangs_geschaefts_dokument; --"))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(autoMahnVersandService);
        }

        @Test
        @DisplayName("Nicht-numerische ID gibt 400")
        void nichtNumerischeIdGibt400() throws Exception {
            mockMvc.perform(get("/api/ausgangs-dokumente/abc/mahnung-vorschau").param("stufe", "ERSTE_MAHNUNG"))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(autoMahnVersandService);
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
}
