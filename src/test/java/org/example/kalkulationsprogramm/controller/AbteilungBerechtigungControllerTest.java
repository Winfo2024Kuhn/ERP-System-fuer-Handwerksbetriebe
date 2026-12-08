package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.repository.AbteilungDokumentBerechtigungRepository;
import org.example.kalkulationsprogramm.repository.AbteilungRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AbteilungBerechtigungController.class)
@AutoConfigureMockMvc(addFilters = false)
class AbteilungBerechtigungControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AbteilungRepository abteilungRepository;

    @MockitoBean
    private AbteilungDokumentBerechtigungRepository berechtigungRepository;

    private Abteilung abteilung(boolean webseitenPush, boolean freigabePush) {
        Abteilung abteilung = new Abteilung();
        abteilung.setId(3L);
        abteilung.setName("Büro");
        abteilung.setDarfWebseitenAnfragenPushen(webseitenPush);
        abteilung.setDarfFreigabeAnnahmePushen(freigabePush);
        return abteilung;
    }

    @Test
    @DisplayName("Liste liefert das Push-Häkchen für Webseiten-Anfragen mit aus")
    void listeEnthaeltWebseitenPush() throws Exception {
        when(abteilungRepository.findAll()).thenReturn(List.of(abteilung(true, false)));
        when(berechtigungRepository.findByAbteilungId(3L)).thenReturn(List.of());

        mockMvc.perform(get("/api/abteilungen/berechtigungen"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].abteilungId").value(3))
            .andExpect(jsonPath("$[0].darfWebseitenAnfragenPushen").value(true))
            .andExpect(jsonPath("$[0].darfFreigabeAnnahmePushen").value(false));
    }

    @Test
    @DisplayName("Liste zeigt ein abgeschaltetes Webseiten-Push als false, nicht als fehlend")
    void listeZeigtAbgeschaltetenWebseitenPush() throws Exception {
        when(abteilungRepository.findAll()).thenReturn(List.of(abteilung(false, true)));
        when(berechtigungRepository.findByAbteilungId(3L)).thenReturn(List.of());

        mockMvc.perform(get("/api/abteilungen/berechtigungen"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].darfWebseitenAnfragenPushen").value(false));
    }

    @Test
    @DisplayName("Einzelabruf liefert dasselbe Push-Häkchen wie die Liste")
    void einzelabrufEnthaeltWebseitenPush() throws Exception {
        when(abteilungRepository.findById(3L)).thenReturn(Optional.of(abteilung(true, false)));
        when(berechtigungRepository.findByAbteilungId(3L)).thenReturn(List.of());

        mockMvc.perform(get("/api/abteilungen/3/berechtigungen"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfWebseitenAnfragenPushen").value(true));
    }

    @Test
    @DisplayName("Einzelabruf: unbekannte Abteilung liefert 404")
    void einzelabrufUnbekannt() throws Exception {
        when(abteilungRepository.findById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/abteilungen/99/berechtigungen"))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Speichern übernimmt das Webseiten-Push und liefert es zurück")
    void speichernUebernimmtWebseitenPush() throws Exception {
        Abteilung gespeichert = abteilung(false, true);
        when(abteilungRepository.findById(3L)).thenReturn(Optional.of(gespeichert));
        when(abteilungRepository.save(any(Abteilung.class))).thenAnswer(aufruf -> aufruf.getArgument(0));
        when(berechtigungRepository.findByAbteilungId(3L)).thenReturn(List.of());

        mockMvc.perform(put("/api/abteilungen/3/berechtigungen")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"berechtigungen\":[],\"darfWebseitenAnfragenPushen\":true}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfWebseitenAnfragenPushen").value(true));
    }

    @Test
    @DisplayName("Zeiterfassung-Häkchen: Liste liefert es, Speichern übernimmt es, fehlend bleibt unverändert")
    void zeiterfassungHaekchen() throws Exception {
        Abteilung werkstatt = abteilung(false, false);
        werkstatt.setDarfZeiterfassungSehen(true);
        when(abteilungRepository.findAll()).thenReturn(List.of(werkstatt));
        when(abteilungRepository.findById(3L)).thenReturn(Optional.of(werkstatt));
        when(abteilungRepository.save(any(Abteilung.class))).thenAnswer(aufruf -> aufruf.getArgument(0));
        when(berechtigungRepository.findByAbteilungId(3L)).thenReturn(List.of());

        mockMvc.perform(get("/api/abteilungen/berechtigungen"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].darfZeiterfassungSehen").value(true));

        mockMvc.perform(put("/api/abteilungen/3/berechtigungen")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"berechtigungen\":[],\"darfZeiterfassungSehen\":false}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfZeiterfassungSehen").value(false));

        mockMvc.perform(put("/api/abteilungen/3/berechtigungen")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"berechtigungen\":[]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfZeiterfassungSehen").value(false));
    }

    @Test
    @DisplayName("Aufschläge-Häkchen: Liste liefert es, Speichern übernimmt es, fehlend bleibt unverändert")
    void aufschlaegeHaekchen() throws Exception {
        Abteilung buero = abteilung(false, false);
        buero.setDarfAufschlaegeAendern(true);
        when(abteilungRepository.findAll()).thenReturn(List.of(buero));
        when(abteilungRepository.findById(3L)).thenReturn(Optional.of(buero));
        when(abteilungRepository.save(any(Abteilung.class))).thenAnswer(aufruf -> aufruf.getArgument(0));
        when(berechtigungRepository.findByAbteilungId(3L)).thenReturn(List.of());

        mockMvc.perform(get("/api/abteilungen/berechtigungen"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].darfAufschlaegeAendern").value(true));

        mockMvc.perform(put("/api/abteilungen/3/berechtigungen")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"berechtigungen\":[],\"darfAufschlaegeAendern\":false}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfAufschlaegeAendern").value(false));

        buero.setDarfAufschlaegeAendern(true);
        mockMvc.perform(put("/api/abteilungen/3/berechtigungen")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"berechtigungen\":[]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfAufschlaegeAendern").value(true));
    }

    @Test
    @DisplayName("Kostenstellen-Häkchen: Liste liefert es, Speichern übernimmt es, fehlend bleibt unverändert")
    void kostenstellenHaekchen() throws Exception {
        Abteilung buero = abteilung(false, false);
        buero.setDarfKostenstellenVerwalten(true);
        when(abteilungRepository.findAll()).thenReturn(List.of(buero));
        when(abteilungRepository.findById(3L)).thenReturn(Optional.of(buero));
        when(abteilungRepository.save(any(Abteilung.class))).thenAnswer(aufruf -> aufruf.getArgument(0));
        when(berechtigungRepository.findByAbteilungId(3L)).thenReturn(List.of());

        mockMvc.perform(get("/api/abteilungen/berechtigungen"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].darfKostenstellenVerwalten").value(true));

        mockMvc.perform(put("/api/abteilungen/3/berechtigungen")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"berechtigungen\":[],\"darfKostenstellenVerwalten\":false}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfKostenstellenVerwalten").value(false));

        buero.setDarfKostenstellenVerwalten(true);
        mockMvc.perform(put("/api/abteilungen/3/berechtigungen")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"berechtigungen\":[]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfKostenstellenVerwalten").value(true));
    }

    @Test
    @DisplayName("Neue Abteilung darf die Aufschläge zunächst nicht ändern")
    void neueAbteilungDarfAufschlaegeNichtAendern() {
        org.assertj.core.api.Assertions.assertThat(new Abteilung().getDarfAufschlaegeAendern()).isFalse();
    }

    @Test
    @DisplayName("Neue Abteilung darf Kostenstellen zunächst nicht verwalten")
    void neueAbteilungDarfKostenstellenNichtVerwalten() {
        org.assertj.core.api.Assertions.assertThat(new Abteilung().getDarfKostenstellenVerwalten()).isFalse();
    }

    @Test
    @DisplayName("Neue Abteilung: Zeiterfassung standardmäßig ausgeblendet (Datenschutz)")
    void neueAbteilungSiehtZeiterfassungNicht() {
        org.assertj.core.api.Assertions.assertThat(new Abteilung().getDarfZeiterfassungSehen()).isFalse();
    }

    @Test
    @DisplayName("Finanzen- und Lohn-Häkchen: Liste liefert sie, Speichern übernimmt sie, fehlend bleibt unverändert")
    void finanzenUndLohnHaekchen() throws Exception {
        Abteilung buchhaltung = abteilung(false, false);
        buchhaltung.setDarfFinanzenSehen(true);
        buchhaltung.setDarfLohnSehen(true);
        when(abteilungRepository.findAll()).thenReturn(List.of(buchhaltung));
        when(abteilungRepository.findById(3L)).thenReturn(Optional.of(buchhaltung));
        when(abteilungRepository.save(any(Abteilung.class))).thenAnswer(aufruf -> aufruf.getArgument(0));
        when(berechtigungRepository.findByAbteilungId(3L)).thenReturn(List.of());

        mockMvc.perform(get("/api/abteilungen/berechtigungen"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].darfFinanzenSehen").value(true))
            .andExpect(jsonPath("$[0].darfLohnSehen").value(true));

        mockMvc.perform(put("/api/abteilungen/3/berechtigungen")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"berechtigungen\":[],\"darfFinanzenSehen\":false,\"darfLohnSehen\":false}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfFinanzenSehen").value(false))
            .andExpect(jsonPath("$.darfLohnSehen").value(false));

        buchhaltung.setDarfFinanzenSehen(true);
        mockMvc.perform(put("/api/abteilungen/3/berechtigungen")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"berechtigungen\":[],\"darfLohnSehen\":true}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.darfFinanzenSehen").value(true))
            .andExpect(jsonPath("$.darfLohnSehen").value(true));
    }

    @Test
    @DisplayName("Neue Abteilung: Finanzen und Löhne standardmäßig ausgeblendet")
    void neueAbteilungSiehtFinanzenUndLoehneNicht() {
        org.assertj.core.api.Assertions.assertThat(new Abteilung().getDarfFinanzenSehen()).isFalse();
        org.assertj.core.api.Assertions.assertThat(new Abteilung().getDarfLohnSehen()).isFalse();
    }
}
