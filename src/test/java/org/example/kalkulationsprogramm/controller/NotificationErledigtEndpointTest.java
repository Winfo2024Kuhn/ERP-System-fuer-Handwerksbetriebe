package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungKategorienErledigtDto;
import org.example.kalkulationsprogramm.service.benachrichtigung.BenachrichtigungService;
import org.example.kalkulationsprogramm.service.benachrichtigung.BenachrichtigungZuruecknahme;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Glocke: Einträge und ganze Spalten erledigen – Anmeldung, CSRF und Eingabeprüfung. */
@WebMvcTest(controllers = NotificationController.class)
@Import({ SecurityConfig.class, NotificationErledigtEndpointTest.EchteFilterBeans.class })
class NotificationErledigtEndpointTest {

    @org.springframework.boot.test.context.TestConfiguration
    static class EchteFilterBeans {
        @org.springframework.context.annotation.Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private BenachrichtigungService benachrichtigungService;
    @MockitoBean private BenachrichtigungZuruecknahme zuruecknahme;

    private org.springframework.test.web.servlet.ResultActions erledigt(String json) throws Exception {
        return mockMvc.perform(post("/api/notifications/erledigt").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        erledigt("{\"ids\":[\"TERMIN:1\"]}").andExpect(status().isUnauthorized());
        verify(benachrichtigungService, never()).erledigen(any(), any());
    }

    @Test
    @WithMockUser(username = "max")
    void ohneCsrf403() throws Exception {
        mockMvc.perform(post("/api/notifications/erledigt").contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[\"TERMIN:1\"]}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/notifications/erledigt/kategorien").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kategorien\":[\"TERMINE\"]}")).andExpect(status().isForbidden());
        verify(benachrichtigungService, never()).erledigen(any(), any());
    }

    @Test
    @WithMockUser(username = "max")
    void eintraegeErledigen204() throws Exception {
        erledigt("{\"ids\":[\"TERMIN:1\",\"EMAIL:456\",\"MONATSABSCHLUSS:2026-09\"]}").andExpect(status().isNoContent());
        verify(benachrichtigungService).erledigen(eq(List.of("TERMIN:1", "EMAIL:456", "MONATSABSCHLUSS:2026-09")), any());
    }

    @ParameterizedTest
    @WithMockUser(username = "max")
    @ValueSource(strings = {
            "{\"ids\":[]}",
            "{}",
            "{\"ids\":[\"'; DROP TABLE email; --\"]}",
            "{\"ids\":[\"<script>alert(1)</script>\"]}",
            "{\"ids\":[\"TERMIN:../../etc/passwd\"]}",
            "{\"ids\":[\"termin:1\"]}",
            "{\"ids\":[null]}" })
    void ungueltigeEintraege400(String json) throws Exception {
        erledigt(json).andExpect(status().isBadRequest());
        verify(benachrichtigungService, never()).erledigen(any(), any());
    }

    @Test
    @WithMockUser(username = "max")
    void zuLangeOderZuVieleEintraege400() throws Exception {
        erledigt("{\"ids\":[\"TERMIN:" + "1".repeat(10_000) + "\"]}").andExpect(status().isBadRequest());
        String viele = String.join(",", java.util.Collections.nCopies(201, "\"TERMIN:1\""));
        erledigt("{\"ids\":[" + viele + "]}").andExpect(status().isBadRequest());
        verify(benachrichtigungService, never()).erledigen(any(), any());
    }

    @Test
    @WithMockUser(username = "geloescht")
    void ohneProfil401() throws Exception {
        willThrow(new BenachrichtigungService.NichtAngemeldetException()).given(benachrichtigungService)
                .erledigen(any(), any());
        erledigt("{\"ids\":[\"TERMIN:1\"]}").andExpect(status().isUnauthorized());

        given(benachrichtigungService.kategorienErledigen(any(), any(), any()))
                .willThrow(new BenachrichtigungService.NichtAngemeldetException());
        mockMvc.perform(post("/api/notifications/erledigt/kategorien").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"kategorien\":[\"TERMINE\"]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "max")
    void kategorienErledigen200() throws Exception {
        given(benachrichtigungService.kategorienErledigen(eq(List.of("EMAILS_SUPPLIERS", "TERMINE")), isNull(), any()))
                .willReturn(new BenachrichtigungKategorienErledigtDto(2, List.of("EMAIL:5", "TERMIN:1")));
        mockMvc.perform(post("/api/notifications/erledigt/kategorien").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"kategorien\":[\"EMAILS_SUPPLIERS\",\"TERMINE\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.erledigt").value(2))
                .andExpect(jsonPath("$.ids[0]").value("EMAIL:5"))
                .andExpect(jsonPath("$.ids[1]").value("TERMIN:1"));
    }

    @Test
    @WithMockUser(username = "max")
    void kategorienErledigenMitMitarbeiter() throws Exception {
        given(benachrichtigungService.kategorienErledigen(eq(List.of("TERMINE")), eq(5L), any()))
                .willReturn(new BenachrichtigungKategorienErledigtDto(1, List.of("TERMIN:2")));
        mockMvc.perform(post("/api/notifications/erledigt/kategorien").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"kategorien\":[\"TERMINE\"],\"mitarbeiterId\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ids[0]").value("TERMIN:2"));
    }

    @ParameterizedTest
    @WithMockUser(username = "max")
    @ValueSource(strings = {
            "{\"kategorien\":[\"TERMINE\"],\"mitarbeiterId\":0}",
            "{\"kategorien\":[\"TERMINE\"],\"mitarbeiterId\":-1}",
            "{\"kategorien\":[\"TERMINE\"],\"mitarbeiterId\":\"1 OR 1=1\"}",
            "{\"kategorien\":[]}",
            "{\"kategorien\":[\"GIBT_ES_NICHT\"]}",
            "{\"kategorien\":[\"EMAILS_SPAM\"]}",
            "{\"kategorien\":[\"EMAILS_NEWSLETTER\"]}",
            "{\"kategorien\":[\"'; DROP TABLE email; --\"]}",
            "{\"kategorien\":[\"<script>alert(1)</script>\"]}" })
    void ungueltigeKategorien400(String json) throws Exception {
        mockMvc.perform(post("/api/notifications/erledigt/kategorien").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());
        verify(benachrichtigungService, never()).kategorienErledigen(any(), any(), any());
    }

    @ParameterizedTest
    @WithMockUser(username = "max")
    @ValueSource(strings = { "SICHERUNG:ALT-20261009-020000", "UPDATE:20261011-030119", "LK_URLAUB:3:2026-10-01",
            "URLAUBSANTRAG_RUECKZUG:4:2026-10-01T08:15:30.123456", "MEIN_URLAUB_ENTSCHEIDUNG:4:GENEHMIGT",
            "ORGANIGRAMM:4-M-1" })
    void jederSchluesselDerGlockeIstErlaubt(String schluessel) throws Exception {
        String json = "{\"ids\":[\"" + schluessel + "\"]}";
        erledigt(json).andExpect(status().isNoContent());
        zuruecknehmen(json).andExpect(status().isNoContent());
        verify(benachrichtigungService).erledigen(eq(List.of(schluessel)), any());
        verify(zuruecknahme).zuruecknehmen(eq(List.of(schluessel)), any());
    }

    // ── Rückgängig ────────────────────────────────────────────────────────

    private org.springframework.test.web.servlet.ResultActions zuruecknehmen(String json) throws Exception {
        return mockMvc.perform(post("/api/notifications/erledigt/zuruecknehmen").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void zuruecknehmenOhneAnmeldung401() throws Exception {
        zuruecknehmen("{\"ids\":[\"TERMIN:1\"]}").andExpect(status().isUnauthorized());
        verify(zuruecknahme, never()).zuruecknehmen(any(), any());
    }

    @Test
    @WithMockUser(username = "max")
    void zuruecknehmenOhneCsrf403() throws Exception {
        mockMvc.perform(post("/api/notifications/erledigt/zuruecknehmen").contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[\"TERMIN:1\"]}")).andExpect(status().isForbidden());
        verify(zuruecknahme, never()).zuruecknehmen(any(), any());
    }

    @Test
    @WithMockUser(username = "geloescht")
    void zuruecknehmenOhneProfil401() throws Exception {
        willThrow(new BenachrichtigungService.NichtAngemeldetException()).given(zuruecknahme).zuruecknehmen(any(), any());
        zuruecknehmen("{\"ids\":[\"TERMIN:1\"]}").andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @WithMockUser(username = "max")
    @ValueSource(strings = {
            "{\"ids\":[]}",
            "{}",
            "{\"ids\":[\"'; DROP TABLE email; --\"]}",
            "{\"ids\":[\"<script>alert(1)</script>\"]}",
            "{\"ids\":[\"EMAIL:-1/../2\"]}",
            "{\"ids\":[null]}" })
    void zuruecknehmenUngueltig400(String json) throws Exception {
        zuruecknehmen(json).andExpect(status().isBadRequest());
        zuruecknehmen("{\"ids\":[" + String.join(",", java.util.Collections.nCopies(201, "\"TERMIN:1\"")) + "]}")
                .andExpect(status().isBadRequest());
        verify(zuruecknahme, never()).zuruecknehmen(any(), any());
    }

    @Test
    @WithMockUser(username = "max")
    void seiteHoltAlleEintraege() throws Exception {
        given(benachrichtigungService.zusammenfassung(any(), any(), eq(true))).willReturn(
                new org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungZusammenfassungDto(1, 1, 0, List.of(
                        new org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungKategorieDto("UPDATE", "Update", 1, 1, "RefreshCw", "")), List.of(
                        new org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto("UPDATE:1", "UPDATE", "Update fehlgeschlagen", "", "2026-10-11T03:00", "",
                                org.example.kalkulationsprogramm.dto.Benachrichtigung.Meldungsart.ZU_TUN, true, org.example.kalkulationsprogramm.dto.Benachrichtigung.Wegklicken.SPAETER))));
        mockMvc.perform(get("/api/notifications/summary").param("alle", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(1))
                .andExpect(jsonPath("$.zuTunCount").value(1))
                .andExpect(jsonPath("$.neuigkeitenCount").value(0))
                .andExpect(jsonPath("$.categories[0].zuTunCount").value(1))
                .andExpect(jsonPath("$.recentItems[0].art").value("ZU_TUN"))
                .andExpect(jsonPath("$.recentItems[0].dringend").value(true))
                .andExpect(jsonPath("$.recentItems[0].wegklicken").value("SPAETER"));
        verify(benachrichtigungService).zusammenfassung(any(), any(), eq(true));

        mockMvc.perform(get("/api/notifications/summary")).andExpect(status().isOk());
        verify(benachrichtigungService).zusammenfassung(any(), any(), eq(false));
    }

    @ParameterizedTest
    @WithMockUser(username = "max")
    @ValueSource(strings = { "vielleicht", "'; DROP TABLE x; --", "<script>alert(1)</script>" })
    void ungueltigesAlle400(String wert) throws Exception {
        mockMvc.perform(get("/api/notifications/summary").param("alle", wert)).andExpect(status().isBadRequest());
        verify(benachrichtigungService, never()).zusammenfassung(any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void summaryOhneAnmeldung401() throws Exception {
        mockMvc.perform(get("/api/notifications/summary").param("alle", "true")).andExpect(status().isUnauthorized());
        verify(benachrichtigungService, never()).zusammenfassung(any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    @WithMockUser(username = "max")
    void unbekannteKategorieMitVerstaendlicherMeldung() throws Exception {
        mockMvc.perform(post("/api/notifications/erledigt/kategorien").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"kategorien\":[\"GIBT_ES_NICHT\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Diese Kategorie gibt es nicht."));
    }
}
