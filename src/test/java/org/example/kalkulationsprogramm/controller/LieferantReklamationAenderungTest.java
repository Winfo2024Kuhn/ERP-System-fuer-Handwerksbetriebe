package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.kalkulationsprogramm.controller.advice.RestExceptionHandler;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.service.wareneingang.ReklamationAenderung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

/** Status und Löschen laufen über den Service: Er schützt, was zum Nachweis einer Wareneingangskontrolle gehört. */
class LieferantReklamationAenderungTest {

    private final ReklamationAenderung aenderung = mock(ReklamationAenderung.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
            new LieferantReklamationController(null, null, null, null, null, null, aenderung))
            .setControllerAdvice(new RestExceptionHandler(null)).build();

    @Test
    @DisplayName("Antworten wie bisher: 200 und 204, sonst 404")
    void antworten() throws Exception {
        when(aenderung.aendereStatus(eq(5L), eq(ReklamationStatus.ABGESCHLOSSEN), any())).thenReturn(true);
        when(aenderung.loesche(5L)).thenReturn(true);

        mockMvc.perform(patch("/api/reklamationen/5/status").param("status", "ABGESCHLOSSEN"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/reklamationen/5")).andExpect(status().isNoContent());
        for (String id : new String[] { "0", "-1", "9223372036854775807" }) {
            mockMvc.perform(patch("/api/reklamationen/" + id + "/status").param("status", "OFFEN"))
                    .andExpect(status().isNotFound());
            mockMvc.perform(delete("/api/reklamationen/" + id)).andExpect(status().isNotFound());
        }
        mockMvc.perform(patch("/api/reklamationen/5/status").param("status", "' OR 1=1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Gehört sie zu einer Kontrolle: 409 mit der Meldung des Service")
    void gesperrt() throws Exception {
        var gesperrt = new ResponseStatusException(HttpStatus.CONFLICT, "Schließ sie ab.");
        when(aenderung.loesche(5L)).thenThrow(gesperrt);
        when(aenderung.aendereStatus(eq(5L), any(), any())).thenThrow(gesperrt);

        mockMvc.perform(delete("/api/reklamationen/5")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Schließ sie ab."));
        mockMvc.perform(patch("/api/reklamationen/5/status").param("status", "OFFEN"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("Schließ sie ab."));
    }
}
