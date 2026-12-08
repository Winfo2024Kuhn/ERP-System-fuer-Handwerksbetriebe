package org.example.kalkulationsprogramm.controller;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** MockMvc-Tests für {@link ProjektZeitauswertungController} (aus dem früheren ZeitverwaltungControllerTest, Issue #451). */
@WebMvcTest(ProjektZeitauswertungController.class)
@AutoConfigureMockMvc(addFilters = false)
class ProjektZeitauswertungControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ZeitbuchungRepository zeitbuchungRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.ProjektAuswertungPdfService projektAuswertungPdfService;

    private static Mitarbeiter mitarbeiter(long id, String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(vorname);
        m.setNachname(nachname);
        return m;
    }

    @Test
    void projektAuswertung_FiltertNachMitarbeiterUndReichtFilterAnsPdfWeiter() throws Exception {
        org.example.kalkulationsprogramm.domain.Projekt projekt = new org.example.kalkulationsprogramm.domain.Projekt();
        projekt.setId(5L);
        projekt.setBauvorhaben("Geländer Musterstraße");
        Zeitbuchung vonMax = new Zeitbuchung();
        vonMax.setProjekt(projekt);
        vonMax.setMitarbeiter(mitarbeiter(1L, "Max", "Mustermann"));
        vonMax.setStartZeit(LocalDateTime.of(2026, 9, 1, 8, 0));
        vonMax.setAnzahlInStunden(new BigDecimal("2.00"));
        Zeitbuchung vonErika = new Zeitbuchung();
        vonErika.setProjekt(projekt);
        vonErika.setMitarbeiter(mitarbeiter(2L, "Erika", "Musterfrau"));
        vonErika.setStartZeit(LocalDateTime.of(2026, 9, 1, 8, 0));
        vonErika.setAnzahlInStunden(new BigDecimal("3.00"));
        given(zeitbuchungRepository.findByProjektId(5L)).willReturn(List.of(vonMax, vonErika));

        mockMvc.perform(get("/api/zeitverwaltung/auswertung/projekt/5").param("mitarbeiterId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taetigkeiten.length()").value(1))
                .andExpect(jsonPath("$.taetigkeiten[0].anzahlBuchungen").value(1));

        mockMvc.perform(get("/api/zeitverwaltung/auswertung/projekt/5/pdf").param("mitarbeiterId", "abc"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(projektAuswertungPdfService);
    }
}
