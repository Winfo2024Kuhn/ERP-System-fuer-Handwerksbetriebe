package org.example.kalkulationsprogramm.controller;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc-Tests für {@link ZeitbuchungController} (aus dem früheren ZeitverwaltungControllerTest,
 * Issue #451): Bearbeiter aus der Anmeldung, festgeschriebene Monate, Ende vor Beginn, Auto-Stop-Prüffall.
 */
@WebMvcTest(ZeitbuchungController.class)
@Import({org.example.kalkulationsprogramm.service.zeitbuchung.ZeitbuchungBearbeitung.class,
        org.example.kalkulationsprogramm.service.zeitbuchung.ZeitkorrekturRegel.class,
        ZeitbuchungControllerTest.Uhr.class})
@AutoConfigureMockMvc(addFilters = false)
class ZeitbuchungControllerTest {

    @TestConfiguration
    static class Uhr {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ZeitbuchungRepository zeitbuchungRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.MitarbeiterRepository mitarbeiterRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ProjektRepository projektRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository arbeitsgangStundensatzRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ArbeitsgangRepository arbeitsgangRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.ZeitbuchungAuditService auditService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService angemeldeterMitarbeiter;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.MonatsSaldoService monatsSaldoService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.ZeiterfassungEinstellungService einstellungen;

    /** Hier gilt keine Tagesgrenze (Einstellung an); die Grenze selbst prüft {@code ZeitkorrekturSecurityTest}. */
    @BeforeEach
    void andereTageErlaubt() {
        given(einstellungen.nachtraeglicheKorrekturErlaubt()).willReturn(true);
    }

    private static final String KEIN_MITARBEITER =
            org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService.KEIN_MITARBEITER;

    private static Mitarbeiter mitarbeiter(long id, String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(vorname);
        m.setNachname(nachname);
        return m;
    }

    private static Zeitbuchung buchungVon(Mitarbeiter m, long id) {
        Zeitbuchung b = new Zeitbuchung();
        b.setId(id);
        b.setMitarbeiter(m);
        b.setStartZeit(LocalDateTime.of(2026, 9, 1, 7, 0));
        b.setEndeZeit(LocalDateTime.of(2026, 9, 1, 15, 0));
        b.setVersion(1);
        return b;
    }

    @Test
    void updateBuchung_RaeumtPruefKennzeichenDesAutoStopsAb() throws Exception {
        // Sobald ein Mensch die vom Auto-Stop geschätzte Endezeit im Kalender
        // korrigiert (oder bestätigt), ist der Prüffall erledigt - die Buchung
        // darf nicht weiter in der Benachrichtigungs-Glocke hängen.
        Mitarbeiter bearbeiter = new Mitarbeiter();
        bearbeiter.setId(1L);
        bearbeiter.setVorname("Max");
        bearbeiter.setNachname("Mustermann");

        Zeitbuchung buchung = new Zeitbuchung();
        buchung.setId(1903L);
        buchung.setMitarbeiter(bearbeiter);
        buchung.setStartZeit(LocalDateTime.of(2026, 7, 29, 16, 48));
        buchung.setEndeZeit(LocalDateTime.of(2026, 7, 29, 20, 0));
        buchung.setAutomatischBeendet(true);
        buchung.setVersion(2);

        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(bearbeiter);
        given(zeitbuchungRepository.findById(1903L)).willReturn(Optional.of(buchung));
        given(zeitbuchungRepository.save(any(Zeitbuchung.class)))
                .willAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(put("/api/zeitverwaltung/buchungen/1903")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "aenderungsgrund": "Korrektur im Zeiterfassungskalender",
                                  "endeZeit": "2026-07-29T17:00:00"
                                }
                                """))
                .andExpect(status().isOk());

        assertThat(buchung.isAutomatischBeendet()).isFalse();
        assertThat(buchung.getEndeZeit()).isEqualTo(LocalDateTime.of(2026, 7, 29, 17, 0));
    }
    @Test
    void updateBuchung_Gibt409WennMonatFestgeschrieben() throws Exception {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(1L);
        Zeitbuchung b = new Zeitbuchung();
        b.setId(100L);
        b.setMitarbeiter(m);
        b.setStartZeit(LocalDateTime.of(2025, 1, 15, 8, 0));

        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(m);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(b));
        given(monatsSaldoService.isMonatFestgeschrieben(1L, 2025, 1)).willReturn(true);

        mockMvc.perform(put("/api/zeitverwaltung/buchungen/100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aenderungsgrund\":\"Test\",\"notiz\":\"Korrektur\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Dieser Monat ist schon abgeschlossen. Setz zuerst den Monatsabschluss zurück."));
    }
    @Test
    void deleteBuchung_Gibt409WennMonatFestgeschrieben() throws Exception {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(1L);
        Zeitbuchung b = new Zeitbuchung();
        b.setId(100L);
        b.setMitarbeiter(m);
        b.setStartZeit(LocalDateTime.of(2025, 1, 15, 8, 0));

        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(m);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(b));
        given(monatsSaldoService.isMonatFestgeschrieben(1L, 2025, 1)).willReturn(true);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/zeitverwaltung/buchungen/100"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Dieser Monat ist schon abgeschlossen. Setz zuerst den Monatsabschluss zurück."));
    }
    @Test
    void updateBuchung_ProtokolliertAngemeldetenMitarbeiterUndIgnoriertBearbeiterIdImBody() throws Exception {
        Mitarbeiter angemeldet = mitarbeiter(7L, "Max", "Mustermann");
        Zeitbuchung buchung = buchungVon(mitarbeiter(3L, "Erika", "Musterfrau"), 500L);
        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(angemeldet);
        given(zeitbuchungRepository.findById(500L)).willReturn(Optional.of(buchung));
        given(zeitbuchungRepository.save(any(Zeitbuchung.class))).willAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(put("/api/zeitverwaltung/buchungen/500")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aenderungsgrund\":\"Tippfehler\",\"bearbeiterId\":999,\"notiz\":\"x\"}"))
                .andExpect(status().isOk());

        verify(auditService).protokolliereAenderung(eq(buchung), eq(angemeldet),
                eq(org.example.kalkulationsprogramm.domain.ErfassungsQuelle.DESKTOP), eq("Tippfehler"));
        verify(mitarbeiterRepository, never()).findById(999L);
    }
    @Test
    void updateBuchung_OhneZugeordnetenMitarbeiterGibt403UndAendertNichts() throws Exception {
        given(angemeldeterMitarbeiter.bearbeiter(any())).willThrow(
                new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_MITARBEITER));

        mockMvc.perform(put("/api/zeitverwaltung/buchungen/500")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aenderungsgrund\":\"Tippfehler\",\"notiz\":\"x\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(KEIN_MITARBEITER));

        verify(zeitbuchungRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }
    @Test
    void updateBuchung_OhneAenderungsgrundGibt400VorDerBearbeiterPruefung() throws Exception {
        mockMvc.perform(put("/api/zeitverwaltung/buchungen/500")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notiz\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Änderungsgrund ist ein Pflichtfeld"));

        verifyNoInteractions(angemeldeterMitarbeiter);
    }
    @Test
    void deleteBuchung_ProtokolliertStornoImmerMitAngemeldetemMitarbeiter() throws Exception {
        Mitarbeiter angemeldet = mitarbeiter(7L, "Max", "Mustermann");
        Zeitbuchung buchung = buchungVon(mitarbeiter(3L, "Erika", "Musterfrau"), 501L);
        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(angemeldet);
        given(zeitbuchungRepository.findById(501L)).willReturn(Optional.of(buchung));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/zeitverwaltung/buchungen/501")
                        .param("bearbeiterId", "999")
                        .param("grund", "'; DROP TABLE zeitbuchung; --"))
                .andExpect(status().isNoContent());

        verify(auditService).protokolliereStorno(eq(buchung), eq(angemeldet),
                eq(org.example.kalkulationsprogramm.domain.ErfassungsQuelle.DESKTOP),
                eq("'; DROP TABLE zeitbuchung; --"));
        verify(zeitbuchungRepository).deleteById(501L);
        verify(mitarbeiterRepository, never()).findById(999L);
    }
    @Test
    void deleteBuchung_OhneZugeordnetenMitarbeiterGibt403UndLoeschtNichts() throws Exception {
        given(angemeldeterMitarbeiter.bearbeiter(any())).willThrow(
                new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_MITARBEITER));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/zeitverwaltung/buchungen/501"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(KEIN_MITARBEITER));

        verify(zeitbuchungRepository, never()).deleteById(anyLong());
        verifyNoInteractions(auditService);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(longs = {0L, -1L, Long.MAX_VALUE})
    void updateBuchung_UngueltigeIdGibt404(long id) throws Exception {
        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(mitarbeiter(7L, "Max", "Mustermann"));
        given(zeitbuchungRepository.findById(id)).willReturn(Optional.empty());

        mockMvc.perform(put("/api/zeitverwaltung/buchungen/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aenderungsgrund\":\"<script>alert(1)</script>\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Diese Zeitbuchung gibt es nicht mehr."));

        verifyNoInteractions(auditService);
    }
    @Test
    void createBuchung_ProtokolliertErstellungMitAngemeldetemMitarbeiter() throws Exception {
        Mitarbeiter angemeldet = mitarbeiter(7L, "Max", "Mustermann");
        Mitarbeiter betroffen = mitarbeiter(3L, "Erika", "Musterfrau");
        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(angemeldet);
        given(mitarbeiterRepository.findById(3L)).willReturn(Optional.of(betroffen));
        given(zeitbuchungRepository.save(any(Zeitbuchung.class))).willAnswer(inv -> {
            Zeitbuchung b = inv.getArgument(0);
            b.setId(900L);
            return b;
        });

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/zeitverwaltung/buchungen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mitarbeiterId\":3,\"projektId\":-1,\"typ\":\"PAUSE\","
                                + "\"startZeit\":\"2026-09-01T12:00:00\",\"endeZeit\":\"2026-09-01T12:30:00\","
                                + "\"bearbeiterId\":999}"))
                .andExpect(status().isCreated());

        org.mockito.ArgumentCaptor<Zeitbuchung> gespeichert = org.mockito.ArgumentCaptor.forClass(Zeitbuchung.class);
        verify(auditService).protokolliereErstellung(gespeichert.capture(), eq(angemeldet),
                eq(org.example.kalkulationsprogramm.domain.ErfassungsQuelle.DESKTOP));
        assertThat(gespeichert.getValue().getErfasstVon()).isSameAs(angemeldet);
        assertThat(gespeichert.getValue().getErfasstVia())
                .isEqualTo(org.example.kalkulationsprogramm.domain.ErfassungsQuelle.DESKTOP);
        assertThat(gespeichert.getValue().getVersion()).isEqualTo(1);
        verify(mitarbeiterRepository, never()).findById(999L);
    }
    @Test
    void createBuchung_OhneZugeordnetenMitarbeiterGibt403UndLegtNichtsAn() throws Exception {
        given(angemeldeterMitarbeiter.bearbeiter(any())).willThrow(
                new ResponseStatusException(HttpStatus.FORBIDDEN, KEIN_MITARBEITER));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/zeitverwaltung/buchungen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mitarbeiterId\":3,\"projektId\":-1,\"typ\":\"PAUSE\",\"startZeit\":\"2026-09-01T12:00:00\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(KEIN_MITARBEITER));

        verify(zeitbuchungRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }
    @Test
    void createBuchung_Gibt409WennMonatFestgeschrieben() throws Exception {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(1L);
        given(mitarbeiterRepository.findById(1L)).willReturn(Optional.of(m));
        given(monatsSaldoService.isMonatFestgeschrieben(1L, 2025, 1)).willReturn(true);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/zeitverwaltung/buchungen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mitarbeiterId\":1,\"projektId\":-1,\"typ\":\"PAUSE\",\"startZeit\":\"2025-01-15T12:00:00\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Dieser Monat ist schon abgeschlossen. Setz zuerst den Monatsabschluss zurück."));
    }
    @Test
    void createBuchung_EndeVorBeginnGibt400UndLegtNichtsAn() throws Exception {
        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(mitarbeiter(7L, "Max", "Mustermann"));
        given(mitarbeiterRepository.findById(3L)).willReturn(Optional.of(mitarbeiter(3L, "Erika", "Musterfrau")));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/zeitverwaltung/buchungen")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mitarbeiterId\":3,\"projektId\":-1,\"typ\":\"PAUSE\","
                                + "\"startZeit\":\"2026-09-01T22:00:00\",\"endeZeit\":\"2026-09-01T06:00:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(ZeitbuchungController.ENDE_VOR_BEGINN));

        verify(zeitbuchungRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }
    @Test
    void updateBuchung_EndeGleichBeginnGibt400UndProtokolliertNichts() throws Exception {
        Mitarbeiter m = mitarbeiter(1L, "Max", "Mustermann");
        Zeitbuchung b = new Zeitbuchung();
        b.setId(100L);
        b.setMitarbeiter(m);
        b.setStartZeit(LocalDateTime.of(2026, 9, 1, 8, 0));
        b.setEndeZeit(LocalDateTime.of(2026, 9, 1, 12, 0));
        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(m);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(b));

        mockMvc.perform(put("/api/zeitverwaltung/buchungen/100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aenderungsgrund\":\"Test\",\"endeZeit\":\"2026-09-01T08:00:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(ZeitbuchungController.ENDE_VOR_BEGINN));

        verify(zeitbuchungRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    /** Handy stempelt mit Sekunden, der PC schickt HH:mm: Die Antwort nennt die gespeicherte Zeit. */
    @Test
    void updateBuchung_SchliesstMiniUeberlappungUndNenntDieGespeicherteZeit() throws Exception {
        Mitarbeiter m = mitarbeiter(1L, "Max", "Mustermann");
        Zeitbuchung vorher = buchungVon(m, 99L);
        vorher.setEndeZeit(LocalDateTime.of(2026, 9, 1, 16, 43, 55));
        Zeitbuchung b = buchungVon(m, 100L);
        b.setStartZeit(LocalDateTime.of(2026, 9, 1, 16, 43, 55));
        b.setEndeZeit(LocalDateTime.of(2026, 9, 1, 17, 30));
        given(angemeldeterMitarbeiter.bearbeiter(any())).willReturn(m);
        given(zeitbuchungRepository.findById(100L)).willReturn(Optional.of(b));
        given(zeitbuchungRepository.findUeberlappende(eq(1L), any(), any())).willReturn(java.util.List.of(vorher, b));
        given(zeitbuchungRepository.save(any(Zeitbuchung.class))).willAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(put("/api/zeitverwaltung/buchungen/100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aenderungsgrund\":\"Test\",\"startZeit\":\"2026-09-01T16:43:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startZeit").value("16:43"))
                .andExpect(jsonPath("$.startDateTime").value("2026-09-01T16:43:55"))
                .andExpect(jsonPath("$.endeZeit").value("17:30"));
    }
}
