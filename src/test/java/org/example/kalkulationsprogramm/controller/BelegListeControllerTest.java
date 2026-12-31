package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.service.beleg.BelegAbfrage;
import org.example.kalkulationsprogramm.service.beleg.BelegBearbeitung;
import org.example.kalkulationsprogramm.service.beleg.BelegListe;
import org.example.kalkulationsprogramm.service.beleg.BelegUpload;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc-Tests für {@link BelegListeController}: Belegliste seitenweise und Zähler dessen, was
 * noch zu prüfen ist. {@link BelegController} läuft mit, damit sichtbar bleibt, dass
 * {@code /belege/anzahl-eingang} nicht mit {@code /belege/{id}} kollidiert. Dummy-Daten: Max Mustermann.
 */
@WebMvcTest({BelegListeController.class, BelegController.class})
@AutoConfigureMockMvc(addFilters = false)
class BelegListeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean(answers = org.mockito.Answers.CALLS_REAL_METHODS)
    private BelegZugriff zugriff;

    @MockitoBean
    private BelegAbfrage abfrage;

    @MockitoBean
    private BelegUpload upload;

    @MockitoBean
    private BelegBearbeitung bearbeitung;

    @MockitoBean
    private BelegMapper mapper;

    @MockitoBean
    private BelegListe belegListe;

    private UsernamePasswordAuthenticationToken testAuth() {
        FrontendUserPrincipal principal = new FrontendUserPrincipal(
                42L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.ADMIN));
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    @Nested
    @DisplayName("GET /api/buchhaltung/belege (seitenweise) und /belege/anzahl-eingang")
    class BelegeSeitenweise {

        private Mitarbeiter darfSehen() {
            Mitarbeiter caller = new Mitarbeiter();
            caller.setId(42L);
            willReturn(caller).given(zugriff).aufrufer(any(), any());
            willReturn(true).given(zugriff).darfSehen(caller);
            return caller;
        }

        @Test
        @DisplayName("Standardwerte leer/0/50, Antwort im Seiten-Format")
        void standardwerte() throws Exception {
            darfSehen();
            BelegDto.Response b = BelegDto.Response.builder().id(7L).belegNummer("RE-1")
                    .lieferantName("Max Mustermann GmbH").build();
            given(belegListe.seite("bar", null, 0, 50)).willReturn(new Seite<>(List.of(b), 51, 0, 50));

            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth()).param("ansicht", "bar"))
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
            given(belegListe.seite("rechnungen", "<script>alert(1)</script>", -1, 100_000))
                    .willReturn(new Seite<>(List.of(), 0, 0, 100));
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth())
                            .param("ansicht", "rechnungen").param("suche", "<script>alert(1)</script>")
                            .param("seite", "-1").param("groesse", "100000"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.seitenGroesse").value(100));

            given(belegListe.seite("kassenbons", "'; DROP TABLE beleg; --", 0, 50))
                    .willReturn(new Seite<>(List.of(), 0, 0, 50));
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth())
                            .param("ansicht", "kassenbons").param("suche", "'; DROP TABLE beleg; --"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.gesamt").value(0));
        }

        @Test
        @DisplayName("Unbekannte Ansicht und zu lange Suche → 400 mit Meldung")
        void fehlerMeldungen() throws Exception {
            darfSehen();
            given(belegListe.seite(eq("alle"), any(), anyInt(), anyInt()))
                    .willThrow(new UngueltigeEingabeException("Diese Ansicht gibt es nicht."));
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth()).param("ansicht", "alle"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Diese Ansicht gibt es nicht."));

            given(belegListe.seite(eq("kassenbons"), eq("x".repeat(101)), anyInt(), anyInt()))
                    .willThrow(new UngueltigeEingabeException("Der Suchbegriff ist zu lang (höchstens 100 Zeichen)."));
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth())
                            .param("ansicht", "kassenbons").param("suche", "x".repeat(101)))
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
            willReturn(caller).given(zugriff).aufrufer(any(), any());
            willReturn(false).given(zugriff).darfSehen(caller);
            mockMvc.perform(get("/api/buchhaltung/belege").principal(testAuth()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(BelegZugriff.KEIN_RECHT));
            mockMvc.perform(get("/api/buchhaltung/belege/anzahl-eingang").principal(testAuth()))
                    .andExpect(status().isForbidden());

            willReturn(null).given(zugriff).aufrufer(any(), any());
            mockMvc.perform(get("/api/buchhaltung/belege")).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/buchhaltung/belege/anzahl-eingang")).andExpect(status().isForbidden());
            verifyNoInteractions(belegListe);
        }

        @Test
        @DisplayName("anzahl-eingang zählt je Ansicht und kollidiert nicht mit /belege/{id}")
        void anzahlEingang() throws Exception {
            darfSehen();
            given(belegListe.anzahlEingang()).willReturn(
                    new BelegDto.AnzahlEingang(3L, new BigDecimal("84.20"), 12L, 1L));
            mockMvc.perform(get("/api/buchhaltung/belege/anzahl-eingang").principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.bar").value(3))
                    .andExpect(jsonPath("$.barSumme").value(84.20))
                    .andExpect(jsonPath("$.rechnungen").value(12))
                    .andExpect(jsonPath("$.bons").value(1));
            verify(abfrage, never()).beleg(any());

            given(abfrage.beleg(5L)).willReturn(BelegDto.Response.builder().id(5L).build());
            mockMvc.perform(get("/api/buchhaltung/belege/5").principal(testAuth()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(5));
        }
    }
}
