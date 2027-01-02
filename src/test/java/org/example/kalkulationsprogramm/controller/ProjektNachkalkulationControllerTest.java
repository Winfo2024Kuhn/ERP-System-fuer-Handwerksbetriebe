package org.example.kalkulationsprogramm.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektErgebnis;
import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektNachkalkulationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Ergebnis eines Projekts über die echte Filterkette: Anmeldung, Rechnungsrecht, unbekanntes Projekt. */
@WebMvcTest(controllers = ProjektNachkalkulationController.class)
@Import({ SecurityConfig.class, ProjektNachkalkulationControllerTest.EchteFilterBeans.class })
class ProjektNachkalkulationControllerTest {

    private static final String PFAD = "/api/projekte/99/nachkalkulation";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private ProjektNachkalkulationService nachkalkulation;
    @MockitoBean private LieferantDokumentZugriffService zugriff;

    private void darfSehen(EnumSet<LieferantDokumentTyp> typen) {
        when(zugriff.sichtbareTypen(any(), any())).thenReturn(Optional.of(typen));
    }

    private void projektMitErgebnis() {
        when(nachkalkulation.fuerProjekt(99L)).thenReturn(Optional.of(new ProjektErgebnis(new BigDecimal("1000.00"),
                new BigDecimal("360.00"), new BigDecimal("210.00"), new BigDecimal("20.00"), new BigDecimal("410.00"))));
    }

    @Test
    @WithMockUser
    @DisplayName("200 mit Netto, Arbeit, Material und Ergebnis – auch wenn nur Rechnungen sichtbar sind")
    void volleSumme() throws Exception {
        darfSehen(EnumSet.of(LieferantDokumentTyp.RECHNUNG));
        projektMitErgebnis();

        mockMvc.perform(get(PFAD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.netto").value(1000.00))
                .andExpect(jsonPath("$.arbeitskosten").value(360.00))
                .andExpect(jsonPath("$.kundenabzuege").value(20.00))
                .andExpect(jsonPath("$.material").value(210.00))
                .andExpect(jsonPath("$.ergebnis").value(410.00));
    }

    @Test
    @WithMockUser
    @DisplayName("Ohne Recht auf Lieferantenrechnungen sind Material und Ergebnis leer")
    void ohneRechnungsrecht() throws Exception {
        darfSehen(EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN));
        projektMitErgebnis();

        mockMvc.perform(get(PFAD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.netto").value(1000.00))
                .andExpect(jsonPath("$.arbeitskosten").value(360.00))
                .andExpect(jsonPath("$.kundenabzuege").value(20.00))
                .andExpect(jsonPath("$.material").value(nullValue()))
                .andExpect(jsonPath("$.ergebnis").value(nullValue()));
    }

    @Test
    @DisplayName("Ohne Anmeldung 401, ohne etwas zu laden")
    void ohneAnmeldung() throws Exception {
        mockMvc.perform(get(PFAD)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(PFAD).param("token", "'; DROP TABLE projekt; --")).andExpect(status().isUnauthorized());
        verifyNoInteractions(nachkalkulation);
    }

    @Test
    @WithMockUser
    @DisplayName("401, wenn der Zugriffsdienst den Aufrufer nicht kennt")
    void unbekannterAufrufer() throws Exception {
        when(zugriff.sichtbareTypen(any(), any())).thenReturn(Optional.empty());

        mockMvc.perform(get(PFAD)).andExpect(status().isUnauthorized());
        verifyNoInteractions(nachkalkulation);
    }

    @ParameterizedTest
    @WithMockUser
    @ValueSource(longs = { 0L, -1L, Long.MAX_VALUE })
    @DisplayName("Unbekanntes Projekt: 404 mit verständlichem Satz")
    void unbekanntesProjekt(long id) throws Exception {
        darfSehen(EnumSet.allOf(LieferantDokumentTyp.class));
        when(nachkalkulation.fuerProjekt(eq(id))).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/projekte/" + id + "/nachkalkulation")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Das Projekt wurde nicht gefunden."));
    }

    @Test
    @WithMockUser
    @DisplayName("Keine Zahl als Projekt-ID: 400")
    void ungueltigeId() throws Exception {
        mockMvc.perform(get("/api/projekte/<script>/nachkalkulation")).andExpect(status().isBadRequest());
    }
}
