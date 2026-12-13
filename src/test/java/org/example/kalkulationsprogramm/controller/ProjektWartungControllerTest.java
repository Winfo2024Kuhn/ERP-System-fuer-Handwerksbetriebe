package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.kalkulationsprogramm.config.ClientIpConfig;
import org.example.kalkulationsprogramm.service.dokumentbetrag.RabattKorrekturlauf;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ProjektWartungController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ClientIpConfig.class)
class ProjektWartungControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjektpreisService projektpreisService;

    @MockitoBean
    private RabattKorrekturlauf rabattKorrekturlauf;

    @Test
    void tragePreiseNach_liefertAnzahlGeprueterUndNachgetragenerProjekte() throws Exception {
        when(projektpreisService.trageFehlendePreiseNach())
                .thenReturn(new ProjektpreisService.PreisNachtragErgebnis(7, 4));

        mockMvc.perform(post("/api/admin/projekte/preise-nachtragen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geprueft").value(7))
                .andExpect(jsonPath("$.nachgetragen").value(4));

        verify(projektpreisService).trageFehlendePreiseNach();
    }

    @Test
    void tragePreiseNach_meldetNullWennEsNichtsNachzutragenGibt() throws Exception {
        when(projektpreisService.trageFehlendePreiseNach())
                .thenReturn(new ProjektpreisService.PreisNachtragErgebnis(0, 0));

        mockMvc.perform(post("/api/admin/projekte/preise-nachtragen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geprueft").value(0))
                .andExpect(jsonPath("$.nachgetragen").value(0));
    }

    @Test
    void korrigiereRabattBetraege_liefertGeprueftKorrigiertUndProjektzahl() throws Exception {
        when(rabattKorrekturlauf.korrigiereRabattBetraege(any(), any()))
                .thenReturn(new RabattKorrekturlauf.RabattKorrekturErgebnis(12, 5, 3));

        mockMvc.perform(post("/api/admin/projekte/rabatt-betraege-korrigieren"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geprueft").value(12))
                .andExpect(jsonPath("$.korrigiert").value(5))
                .andExpect(jsonPath("$.projektePreisNeu").value(3));

        verify(rabattKorrekturlauf).korrigiereRabattBetraege(any(), any());
    }

    @Test
    void korrigiereRabattBetraege_meldetNullWennNichtsZuKorrigierenIst() throws Exception {
        when(rabattKorrekturlauf.korrigiereRabattBetraege(any(), any()))
                .thenReturn(new RabattKorrekturlauf.RabattKorrekturErgebnis(0, 0, 0));

        mockMvc.perform(post("/api/admin/projekte/rabatt-betraege-korrigieren"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geprueft").value(0))
                .andExpect(jsonPath("$.korrigiert").value(0))
                .andExpect(jsonPath("$.projektePreisNeu").value(0));
    }
}
