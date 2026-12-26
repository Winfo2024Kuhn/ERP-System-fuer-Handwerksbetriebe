package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitSpeichern;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitStatus;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebSpeichern;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebsAbwesenheitDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.AngemeldetesProfil;
import org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitBenutzerListe;
import org.example.kalkulationsprogramm.service.abwesenheit.BetriebsAbwesenheitService;
import org.example.kalkulationsprogramm.service.abwesenheit.PersoenlicheAbwesenheitService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

/** Abwesenheiten mit echter Security-Filterkette: Die eigene stellt jeder ein, die der anderen nur der Admin. */
@WebMvcTest(controllers = EmailAbwesenheitController.class)
@Import({ SecurityConfig.class, EmailAbwesenheitSecurityTest.EchteFilterBeans.class })
class EmailAbwesenheitSecurityTest {

    private static final String BASIS = "/api/email/abwesenheit";
    private static final LocalDate VON = LocalDate.of(2026, 12, 23);
    private static final LocalDate BIS = LocalDate.of(2027, 1, 10);
    private static final String EINGABE = "{\"von\":\"2026-12-23\",\"bis\":\"2027-01-10\",\"aktiv\":true,\"nachricht\":\"<p>x</p>\",\"signaturAnhaengen\":true";
    private static final AbwesenheitSpeichern ERWARTET = new AbwesenheitSpeichern(null, VON, BIS, true, null, "<p>x</p>", true);
    private static final AbwesenheitDto DTO = new AbwesenheitDto(3L, VON, BIS, true, AbwesenheitStatus.GEPLANT, "Weg", "<p>x</p>", true);

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private AngemeldetesProfil angemeldet;
    @MockitoBean private PersoenlicheAbwesenheitService persoenlich;
    @MockitoBean private AbwesenheitBenutzerListe benutzerListe;
    @MockitoBean private BetriebsAbwesenheitService betrieb;

    private int statusVon(String methode, String pfad, boolean mitCsrf) throws Exception {
        var anfrage = json(request(HttpMethod.valueOf(methode), BASIS + pfad), EINGABE + "}");
        return mockMvc.perform(mitCsrf ? anfrage.with(csrf()) : anfrage).andReturn().getResponse().getStatus();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder anfrage, String inhalt) {
        return anfrage.contentType(MediaType.APPLICATION_JSON).content(inhalt);
    }

    @ParameterizedTest
    @CsvSource({ "GET,/benutzer", "GET,/benutzer/5", "POST,/benutzer/5", "DELETE,/benutzer/5/3", "GET,/benutzer/5/vergangene" })
    @WithMockUser(roles = "USER")
    @DisplayName("Andere Benutzer: nur Admins")
    void andereNurAdmin(String methode, String pfad) throws Exception {
        assertThat(statusVon(methode, pfad, true)).isEqualTo(403);
        verifyNoInteractions(persoenlich, benutzerListe);
    }

    @ParameterizedTest
    @CsvSource({ "GET,/meine", "POST,/meine", "DELETE,/meine/3", "GET,/meine/vergangene", "GET,/benutzer", "POST,/benutzer/5",
            "GET,/betrieb", "GET,/betrieb/vorgaben", "POST,/betrieb", "DELETE,/betrieb/3" })
    @DisplayName("Ohne Anmeldung: 401")
    void anonym(String methode, String pfad) throws Exception {
        assertThat(statusVon(methode, pfad, true)).isEqualTo(401);
        verifyNoInteractions(persoenlich, benutzerListe, betrieb);
    }

    @ParameterizedTest
    @CsvSource({ "POST,/meine", "DELETE,/meine/3", "POST,/benutzer/5", "DELETE,/benutzer/5/3", "POST,/betrieb", "DELETE,/betrieb/3" })
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Ohne CSRF-Token: 403")
    void ohneCsrf(String methode, String pfad) throws Exception {
        assertThat(statusVon(methode, pfad, false)).isEqualTo(403);
        verifyNoInteractions(persoenlich, betrieb);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("/meine: Das Profil kommt nur aus der Anmeldung, egal was der Client mitschickt")
    void meineNurEigene() throws Exception {
        given(angemeldet.id(any())).willReturn(5L);
        given(persoenlich.speichern(5L, ERWARTET, true)).willReturn(DTO);
        given(persoenlich.vergangene(anyLongId(), anyInt(), anyInt())).willReturn(new Seite<>(List.of(DTO), 1, 0, 25));

        mockMvc.perform(json(post(BASIS + "/meine?profilId=6"), EINGABE + ",\"profilId\":6}").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3)).andExpect(jsonPath("$.von").value("2026-12-23"))
                .andExpect(jsonPath("$.status").value("GEPLANT"));
        mockMvc.perform(get(BASIS + "/meine?profilId=6")).andExpect(status().isOk());
        mockMvc.perform(get(BASIS + "/meine/vergangene?profilId=6")).andExpect(status().isOk()).andExpect(jsonPath("$.gesamt").value(1));
        mockMvc.perform(delete(BASIS + "/meine/3?profilId=6").with(csrf())).andExpect(status().isNoContent());

        verify(persoenlich).laden(5L);
        verify(persoenlich).vergangene(5L, 0, 25);
        verify(persoenlich).loeschen(5L, 3L);
    }

    private static Long anyLongId() {
        return any(Long.class);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Admin: Liste mit Suche, laden, speichern, löschen für einen Benutzer")
    void admin() throws Exception {
        given(persoenlich.speichern(6L, ERWARTET, false)).willReturn(DTO);
        given(benutzerListe.seite(anyInt(), anyInt(), any())).willReturn(new Seite<>(List.of(), 0, 0, 25));

        mockMvc.perform(get(BASIS + "/benutzer").param("suche", "' OR 1=1 --")).andExpect(status().isOk());
        mockMvc.perform(get(BASIS + "/benutzer?seite=2&groesse=50")).andExpect(status().isOk());
        mockMvc.perform(get(BASIS + "/benutzer/6")).andExpect(status().isOk());
        mockMvc.perform(json(post(BASIS + "/benutzer/6"), EINGABE + "}").with(csrf())).andExpect(status().isOk());
        mockMvc.perform(delete(BASIS + "/benutzer/6/3").with(csrf())).andExpect(status().isNoContent());
        mockMvc.perform(get(BASIS + "/benutzer/6/vergangene?seite=1&groesse=10")).andExpect(status().isOk());

        verify(benutzerListe).seite(0, 25, "' OR 1=1 --");
        verify(benutzerListe).seite(2, 50, null);
        verify(persoenlich).laden(6L);
        verify(persoenlich).loeschen(6L, 3L);
        verify(persoenlich).vergangene(6L, 1, 10);
        verifyNoInteractions(angemeldet);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Betrieb: Rechte prüft der Dienst, seine 403-Meldung kommt an")
    void betrieb() throws Exception {
        given(betrieb.speichern(any(), any())).willThrow(new AccessDeniedException("Firmenurlaub für alle Postfächer stellt ein Admin ein."));

        mockMvc.perform(get(BASIS + "/betrieb")).andExpect(status().isOk());
        mockMvc.perform(get(BASIS + "/betrieb/vorgaben")).andExpect(status().isOk());
        mockMvc.perform(delete(BASIS + "/betrieb/3").with(csrf())).andExpect(status().isNoContent());
        mockMvc.perform(json(post(BASIS + "/betrieb"), EINGABE + ",\"titel\":\"Betriebsferien\",\"allePostfaecher\":true,\"postfachIds\":[1]}").with(csrf()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("Firmenurlaub für alle Postfächer stellt ein Admin ein."));

        verify(betrieb).liste(eq(0), eq(25), any());
        verify(betrieb).loeschen(eq(3L), any());
        verify(betrieb).speichern(eq(new BetriebSpeichern(null, VON, BIS, true, null, "<p>x</p>", true, "Betriebsferien", true, List.of(1L))), any());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("BetriebsAbwesenheit steht flach im JSON, wie im Vertrag")
    void betriebJson() throws Exception {
        given(betrieb.speichern(any(), any())).willReturn(new BetriebsAbwesenheitDto(3L, VON, BIS, true, AbwesenheitStatus.GEPLANT,
                "Weg", "<p>x</p>", false, "Firmenurlaub", true, List.of()));

        mockMvc.perform(json(post(BASIS + "/betrieb"), EINGABE + ",\"allePostfaecher\":true}").with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.titel").value("Firmenurlaub")).andExpect(jsonPath("$.allePostfaecher").value(true))
                .andExpect(jsonPath("$.bis").value("2027-01-10")).andExpect(jsonPath("$.postfaecher").isEmpty());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Fehler kommen als {message}: 400 aus der Prüfung, 404 für fremde Einträge")
    void fehler() throws Exception {
        given(angemeldet.id(any())).willReturn(5L);
        given(persoenlich.speichern(any(), any(), eq(true))).willThrow(new UngueltigeEingabeException("Bitte schreib eine Nachricht."));
        willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Abwesenheit gibt es nicht mehr.")).given(persoenlich).loeschen(5L, 99L);

        mockMvc.perform(json(post(BASIS + "/meine"), EINGABE + "}").with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte schreib eine Nachricht."));
        mockMvc.perform(delete(BASIS + "/meine/99").with(csrf())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Diese Abwesenheit gibt es nicht mehr."));
    }

    @ParameterizedTest
    @ValueSource(strings = { "/benutzer/1' OR '1'='1", "/benutzer/<script>alert(1)<%2Fscript>", "/benutzer/abc", "/benutzer/5/vergangene?seite=x" })
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Unsinnige IDs und Seiten: 400")
    void ungueltigeIds(String pfad) throws Exception {
        assertThat(mockMvc.perform(get(java.net.URI.create((BASIS + pfad).replace(" ", "%20").replace("<", "%3C").replace(">", "%3E"))))
                .andReturn().getResponse().getStatus()).isEqualTo(400);
        verifyNoInteractions(persoenlich, benutzerListe);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Kaputtes Datum im Body: 400, kein Serverfehler")
    void kaputterBody() throws Exception {
        given(angemeldet.id(any())).willReturn(5L);
        for (String body : new String[] { "{\"von\":\"31.12.2026\"}", "{\"von\":\"2026-13-40\"}", "[]", "" }) {
            assertThat(mockMvc.perform(json(post(BASIS + "/meine"), body).with(csrf())).andReturn().getResponse().getStatus()).isEqualTo(400);
        }
        verifyNoInteractions(persoenlich);
    }
}
