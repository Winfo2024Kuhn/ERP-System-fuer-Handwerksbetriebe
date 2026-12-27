package org.example.kalkulationsprogramm.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.service.AbwesenheitService;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.WerktageRechner;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachter;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachterErmittlung;
import org.example.kalkulationsprogramm.service.sichtregel.SichtRegeln;
import org.example.kalkulationsprogramm.service.teamkalender.TeamAbwesenheiten;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/**
 * Abwesenheit buchen (Fehler als Klartext, 409 bei festgeschriebenem Monat –
 * Issue #269, Punkt 8) und Team-Kalender ohne Krankheitsgrund für Unbefugte
 * (Issue #268), mit Block, Antrag und Notiz je Tag. Dummy-Daten: Max Mustermann, Erika Musterfrau.
 */
@WebMvcTest(AbwesenheitController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({TeamAbwesenheiten.class, WerktageRechner.class})
class AbwesenheitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AbwesenheitService abwesenheitService;
    @MockitoBean
    private SichtBetrachterErmittlung sichtBetrachterErmittlung;
    @MockitoBean
    private SichtRegeln sichtRegeln;
    @MockitoBean
    private AbwesenheitRepository abwesenheitRepository;
    @MockitoBean
    private FeiertagService feiertagService;

    private static final String BODY = """
            {"mitarbeiterId":1,"datum":"2026-08-03","typ":"URLAUB","halberTag":true}
            """;

    /** Ohne gespeicherte Regeln gelten die Standardwerte: Krankheit nur für Berechtigte, Urlaub für alle. */
    private void sicht(SichtBetrachter betrachter) {
        when(sichtBetrachterErmittlung.aus(any())).thenReturn(betrachter);
        when(sichtRegeln.fuer(betrachter)).thenReturn(new SichtRegeln.Sichten(betrachter, java.util.Map.of()));
    }

    private static Abwesenheit abwesenheit(long id, long mitarbeiterId, String vorname, AbwesenheitsTyp typ) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(mitarbeiterId);
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        Abwesenheit a = new Abwesenheit();
        a.setId(id);
        a.setMitarbeiter(m);
        a.setTyp(typ);
        a.setDatum(LocalDate.of(2026, 8, 3));
        a.setStunden(new BigDecimal("8.00"));
        return a;
    }

    @Test
    void buchen_erfolgLiefert201() throws Exception {
        Abwesenheit gebucht = abwesenheit(5L, 1L, "Max", AbwesenheitsTyp.URLAUB);
        gebucht.setStunden(new BigDecimal("4.00"));
        when(abwesenheitService.bucheAbwesenheit(eq(1L), eq(LocalDate.of(2026, 8, 3)), eq(AbwesenheitsTyp.URLAUB),
                eq(true), any())).thenReturn(gebucht);

        mockMvc.perform(post("/api/abwesenheit").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.stunden").value(4.0));
    }

    @Test
    void buchen_festgeschriebenerMonatLiefert409StattServerfehler() throws Exception {
        when(abwesenheitService.bucheAbwesenheit(any(), any(), any(), anyBoolean(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                        "Dieser Monat ist bereits festgeschrieben. Bitte setzen Sie zuerst den Monatsabschluss zurück."));

        mockMvc.perform(post("/api/abwesenheit").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "Dieser Monat ist bereits festgeschrieben. Bitte setzen Sie zuerst den Monatsabschluss zurück."));
    }

    @Test
    void buchen_regelverstossLiefert400MitMeldung() throws Exception {
        when(abwesenheitService.bucheAbwesenheit(any(), any(), any(), anyBoolean(), any()))
                .thenThrow(new IllegalStateException("Nicht genügend Überstunden für den Zeitausgleich."));

        mockMvc.perform(post("/api/abwesenheit").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Nicht genügend Überstunden für den Zeitausgleich."));
    }

    @Test
    void buchen_ungueltigeEingabenLiefern400OhneServiceAufruf() throws Exception {
        String[] kaputt = {
                "{\"datum\":\"2026-08-03\",\"typ\":\"URLAUB\"}",
                "{\"mitarbeiterId\":1,\"datum\":\"'; DROP TABLE abwesenheit; --\",\"typ\":\"URLAUB\"}",
                "{\"mitarbeiterId\":1,\"datum\":\"2026-08-03\",\"typ\":\"<script>alert(1)</script>\"}",
                "{\"mitarbeiterId\":1,\"datum\":\"2026-08-03\",\"typ\":\"URLAUB\",\"stunden\":\"viel\"}"
        };
        for (String body : kaputt) {
            mockMvc.perform(post("/api/abwesenheit").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Die Angaben zur Abwesenheit sind unvollständig oder ungültig."));
        }
        verify(abwesenheitService, never()).bucheAbwesenheit(any(), any(), any(), anyBoolean(), any());
    }

    @Test
    void mitarbeiterListe_tagOhneAntrag_liefert200StattServerfehler() throws Exception {
        Abwesenheit automatisch = abwesenheit(5L, 1L, "Max", AbwesenheitsTyp.KRANKHEIT);
        automatisch.setStunden(new BigDecimal("8.00"));
        when(abwesenheitService.getAbwesenheitenByMitarbeiterAndZeitraum(eq(1L), any(), any())).thenReturn(List.of(automatisch));

        mockMvc.perform(get("/api/abwesenheit/mitarbeiter/1?von=2026-08-01&bis=2026-08-31")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].typ").value("KRANKHEIT")).andExpect(jsonPath("$[0].urlaubsantragId").isEmpty());
    }

    @Test
    void team_ohneRecht_krankheitAnderer_wirdAbwesend_eigeneBleibtKrankheit() throws Exception {
        sicht(new SichtBetrachter(false, 1L, java.util.Set.of()));
        Abwesenheit fremdeKrankheit = abwesenheit(2L, 2L, "Erika", AbwesenheitsTyp.KRANKHEIT);
        fremdeKrankheit.setNotiz("Krankheit (abzgl. 2 h)");
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(
                abwesenheit(1L, 1L, "Max", AbwesenheitsTyp.KRANKHEIT),
                fremdeKrankheit,
                abwesenheit(3L, 3L, "Rita", AbwesenheitsTyp.URLAUB)));

        mockMvc.perform(get("/api/abwesenheit/team").param("von", "2026-08-01").param("bis", "2026-08-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mitarbeiterName").value("Erika Mustermann"))
                .andExpect(jsonPath("$[0].typ").value("ABWESEND"))
                .andExpect(jsonPath("$[0].notiz").value(nullValue()))
                .andExpect(jsonPath("$[1].typ").value("KRANKHEIT"))
                .andExpect(jsonPath("$[2].typ").value("URLAUB"));
    }

    @Test
    void team_adminOderGf_siehtKrankheitUndNotiz_alleFelderDesVertrags() throws Exception {
        sicht(new SichtBetrachter(true, null, java.util.Set.of()));
        Abwesenheit krank = abwesenheit(2L, 2L, "Erika", AbwesenheitsTyp.KRANKHEIT);
        krank.setNotiz("<script>alert(1)</script>");
        when(abwesenheitRepository.findFuerTeamkalender(any(), any())).thenReturn(List.of(krank));

        mockMvc.perform(get("/api/abwesenheit/team").param("von", "2026-08-01").param("bis", "2026-08-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[0].datum").value("2026-08-03"))
                .andExpect(jsonPath("$[0].typ").value("KRANKHEIT"))
                .andExpect(jsonPath("$[0].stunden").value(8.0))
                .andExpect(jsonPath("$[0].mitarbeiterId").value(2))
                .andExpect(jsonPath("$[0].zeitraumVon").value("2026-08-03"))
                .andExpect(jsonPath("$[0].zeitraumBis").value("2026-08-03"))
                .andExpect(jsonPath("$[0].tageImBlock").value(1))
                .andExpect(jsonPath("$[0].urlaubsantragId").value(nullValue()))
                .andExpect(jsonPath("$[0].antragStatus").value(nullValue()))
                // Notiz geht als JSON-Text hinaus; das Frontend zeigt sie als Text, nie als HTML.
                .andExpect(jsonPath("$[0].notiz").value("<script>alert(1)</script>"));
    }

    @Test
    void team_ungueltigesDatum_liefert400MitMeldung() throws Exception {
        for (String kaputt : new String[] { "gestern", "2026-02-30", "'; DROP TABLE abwesenheit; --" }) {
            mockMvc.perform(get("/api/abwesenheit/team").param("von", kaputt).param("bis", "2026-08-31"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte ein gültiges Datum angeben."));
        }
        verify(abwesenheitRepository, never()).findFuerTeamkalender(any(), any());
    }

    @Test
    void team_leererOderUeberlangerParameter_liefert400MitMeldung() throws Exception {
        for (String kaputt : new String[] { "", "2026-08-01" + "9".repeat(10_001) }) {
            mockMvc.perform(get("/api/abwesenheit/team").param("von", kaputt).param("bis", "2026-08-31"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte ein gültiges Datum angeben."));
        }
        verify(abwesenheitRepository, never()).findFuerTeamkalender(any(), any());
    }

    @Test
    void team_zeitraumUeberDemHoechstmass_liefert400OhneAbfrage() throws Exception {
        mockMvc.perform(get("/api/abwesenheit/team").param("von", "2026-01-01").param("bis", "2027-12-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte höchstens ein Jahr auf einmal abfragen."));
        mockMvc.perform(get("/api/abwesenheit/team").param("von", "0001-01-01").param("bis", "9999-12-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte ein Datum zwischen 2000 und 2100 angeben."));
        verify(abwesenheitRepository, never()).findFuerTeamkalender(any(), any());
        verify(feiertagService, never()).getFeiertageZwischen(any(), any());
    }

    @Test
    void team_bisVorVon_liefert400MitMeldung() throws Exception {
        mockMvc.perform(get("/api/abwesenheit/team").param("von", "2026-08-31").param("bis", "2026-08-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("‚Bis‘ darf nicht vor ‚Von‘ liegen."));
    }
}
