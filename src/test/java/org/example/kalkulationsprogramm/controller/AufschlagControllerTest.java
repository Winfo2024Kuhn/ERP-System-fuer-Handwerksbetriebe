package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.service.AufschlagBerechtigungService;
import org.example.kalkulationsprogramm.service.AufschlagService;
import org.example.kalkulationsprogramm.service.AufschlagService.Aenderungen;
import org.example.kalkulationsprogramm.service.AufschlagService.AllgemeinAenderung;
import org.example.kalkulationsprogramm.service.AufschlagService.KategorieAenderung;
import org.example.kalkulationsprogramm.service.AufschlagService.KategorieZeile;
import org.example.kalkulationsprogramm.service.AufschlagService.Uebersicht;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;

/** Mit der echten Fehlerbehandlung; die Rechteprüfung ist gemockt (sie hat ihren eigenen Test). Die Sicherheitskette prüft {@link AufschlagControllerSecurityTest}. */
@WebMvcTest(AufschlagController.class)
@AutoConfigureMockMvc(addFilters = false)
class AufschlagControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private AufschlagService service;
    @MockitoBean private AufschlagBerechtigungService berechtigung;

    private static Uebersicht uebersicht() {
        return new Uebersicht(new BigDecimal("20.00"), List.of(new KategorieZeile(1, null, "Stahl", new BigDecimal("25.00")), new KategorieZeile(2, 1, "Rohre", null)));
    }

    @Test
    void berechtigungSagtDerOberflaecheObDerKnopfErscheint() throws Exception {
        when(berechtigung.darfAendern(any())).thenReturn(true);
        mvc.perform(get("/api/aufschlaege/berechtigung")).andExpect(status().isOk()).andExpect(jsonPath("$.darfAendern").value(true));

        when(berechtigung.darfAendern(any())).thenReturn(false);
        mvc.perform(get("/api/aufschlaege/berechtigung")).andExpect(status().isOk()).andExpect(jsonPath("$.darfAendern").value(false));
    }

    @Test
    void mitRechtSiehtManDieUebersicht() throws Exception {
        when(service.uebersicht()).thenReturn(uebersicht());

        mvc.perform(get("/api/aufschlaege")).andExpect(status().isOk()).andExpect(content().json("""
                {"allgemein": 20.00, "kategorien": [
                  {"id": 1, "oberkategorieId": null, "name": "Stahl", "prozent": 25.00},
                  {"id": 2, "oberkategorieId": 1, "name": "Rohre", "prozent": null}]}""", JsonCompareMode.STRICT));
    }

    @Test
    void mitRechtSpeichertManAlleAenderungenZusammenUndBekommtDenNeuenStand() throws Exception {
        when(service.speichere(any())).thenReturn(uebersicht());

        speichere("{\"allgemein\":{\"prozent\":15.5},\"kategorien\":[{\"id\":1,\"prozent\":20},{\"id\":2,\"prozent\":null}]}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.allgemein").value(20.0)).andExpect(jsonPath("$.kategorien[1].name").value("Rohre"));

        verify(service).speichere(new Aenderungen(new AllgemeinAenderung(new BigDecimal("15.5")),
                List.of(new KategorieAenderung(1, new BigDecimal("20")), new KategorieAenderung(2, null))));
    }

    @Test
    void fehlenderUndLeererAllgemeinerAufschlagKommenVerschiedenAn() throws Exception {
        when(service.speichere(any())).thenReturn(uebersicht());

        speichere("{}").andExpect(status().isOk());
        speichere("{\"allgemein\":{\"prozent\":null},\"kategorien\":[]}").andExpect(status().isOk());

        verify(service).speichere(new Aenderungen(null, null));
        verify(service).speichere(new Aenderungen(new AllgemeinAenderung(null), List.of()));
    }

    @Test
    void ohneRechtGibtEsWederUebersichtNochAenderung() throws Exception {
        doThrow(new AccessDeniedException("Du darfst die Aufschläge nicht ändern.")).when(berechtigung).verlange(any());

        mvc.perform(get("/api/aufschlaege")).andExpect(status().isForbidden());
        speichere("{\"allgemein\":{\"prozent\":99}}").andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void unsinnigeWerteUndUnbekannteKategorieKommenMitKlartextAn() throws Exception {
        when(service.speichere(any()))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen."))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Einen der Ordner gibt es nicht mehr. Deine übrigen Eingaben sind noch da, speichere noch einmal."));

        speichere("{\"allgemein\":{\"prozent\":-1}}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen."));
        speichere("{\"kategorien\":[{\"id\":99,\"prozent\":5}]}").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Einen der Ordner gibt es nicht mehr. Deine übrigen Eingaben sind noch da, speichere noch einmal."));
    }

    @Test
    void kaputteOderFalscheEingabeGibt400() throws Exception {
        for (String koerper : List.of("", "null", "{kaputt", "{\"allgemein\":{\"prozent\":\"viel\"}}", "{\"allgemein\":{\"prozent\":\"<script>alert(1)</script>\"}}",
                "{\"kategorien\":[{\"id\":\"1'; DROP TABLE kategorie; --\",\"prozent\":5}]}", "{\"kategorien\":[{\"id\":9223372036854775807,\"prozent\":5}]}")) {
            speichere(koerper).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    private ResultActions speichere(String koerper) throws Exception {
        return mvc.perform(put("/api/aufschlaege").contentType(MediaType.APPLICATION_JSON).content(koerper));
    }
}
