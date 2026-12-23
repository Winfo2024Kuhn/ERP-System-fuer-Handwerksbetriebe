package org.example.kalkulationsprogramm.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Nummern.NummernProtokollSeiteDto;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.nummern.NummernEinstellungen;
import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Einstellungen → Nummern für Belege: Rechte, CSRF, Prüfungen und die Form der Antworten. */
@WebMvcTest(NummernEinstellungenController.class)
@Import({ SecurityConfig.class, NummernEinstellungenControllerTest.Beans.class })
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class NummernEinstellungenControllerTest {

    private static final String PFAD = "/api/settings/nummern";
    private static final String GUELTIG = """
            {"bereich":"DOKUMENT","format":"MUSTER","muster":"{JJJJ}-{NR}","praefix":"","suffix":"","zaehltNeu":"JAHR",
             "zaehltJe":"BETRIEB","ersteZahl":1,"naechsteNummer":7,"folgedokumenteUebernehmen":true,
             "dokumentPraefixe":[{"typ":"RECHNUNG","bezeichnung":"Rechnung","praefix":"RE-"}],"version":0}
            """;

    @TestConfiguration
    static class Beans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }

        /** Echte Prüfung und Vorschau, nur die Tabellen liegen im Speicher. */
        @Bean
        NummernEinstellungen nummernEinstellungen() {
            return spy(new TestNummern().einstellungen);
        }
    }

    @Autowired private MockMvc mvc;
    @Autowired private NummernEinstellungen einstellungen;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private FrontendUserProfileRepository profiles;

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder anfrage, String inhalt) {
        return anfrage.contentType(MediaType.APPLICATION_JSON).content(inhalt);
    }

    @Test
    void ohneAnmeldungAbgewiesen() throws Exception {
        mvc.perform(get(PFAD)).andExpect(status().isUnauthorized());
        mvc.perform(get(PFAD + "/protokoll")).andExpect(status().isUnauthorized());
        verifyNoInteractions(einstellungen);
    }

    @Test
    @WithMockUser(roles = "USER")
    void ohneAdminrechtVerboten() throws Exception {
        mvc.perform(get(PFAD)).andExpect(status().isForbidden());
        mvc.perform(get(PFAD + "/protokoll")).andExpect(status().isForbidden());
        mvc.perform(json(put(PFAD + "/DOKUMENT"), GUELTIG).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(json(post(PFAD + "/DOKUMENT/vorschau"), GUELTIG).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(einstellungen);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ohneCsrfVerboten() throws Exception {
        mvc.perform(json(put(PFAD + "/DOKUMENT"), GUELTIG)).andExpect(status().isForbidden());
        mvc.perform(json(post(PFAD + "/DOKUMENT/vorschau"), GUELTIG)).andExpect(status().isForbidden());
        verifyNoInteractions(einstellungen);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ladenLiefertDieFormAusDemVertrag() throws Exception {
        mvc.perform(get(PFAD)).andExpect(status().isOk())
                .andExpect(jsonPath("$.regeln", hasSize(3)))
                .andExpect(jsonPath("$.regeln[0].bereich").value("AUFTRAG"))
                .andExpect(jsonPath("$.regeln[0].format").value("STANDARD"))
                .andExpect(jsonPath("$.regeln[1].muster").value("{JJJJ}/{MM}/{NR:5}"))
                .andExpect(jsonPath("$.regeln[1].zaehltNeu").value("MONAT"))
                .andExpect(jsonPath("$.regeln[1].zaehltJe").value("BETRIEB"))
                .andExpect(jsonPath("$.regeln[1].ersteZahl").value(1))
                .andExpect(jsonPath("$.regeln[1].naechsteNummer").value(1))
                .andExpect(jsonPath("$.regeln[1].folgedokumenteUebernehmen").value(false))
                .andExpect(jsonPath("$.regeln[1].version").value(0))
                .andExpect(jsonPath("$.regeln[1].dokumentPraefixe", hasSize(9)))
                .andExpect(jsonPath("$.regeln[1].dokumentPraefixe[0].typ").value("ANGEBOT"))
                .andExpect(jsonPath("$.regeln[1].dokumentPraefixe[0].bezeichnung").value("Angebot"))
                .andExpect(jsonPath("$.regeln[1].dokumentPraefixe[0].praefix").value("AG-"))
                .andExpect(jsonPath("$.regeln[2].bereich").value("ANFRAGE"));
    }

    @Test
    @WithMockUser(username = "max.mustermann", roles = "ADMIN")
    void speichernUndVeralteteVersion() throws Exception {
        mvc.perform(json(put(PFAD + "/DOKUMENT"), GUELTIG).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.muster").value("{JJJJ}-{NR}"))
                .andExpect(jsonPath("$.naechsteNummer").value(7))
                .andExpect(jsonPath("$.version").value(1));
        verify(einstellungen).speichere(eq("DOKUMENT"), any(), eq("max.mustermann"));
        mvc.perform(json(put(PFAD + "/DOKUMENT"), GUELTIG).with(csrf())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void vorschauLiefertBeispieleUndBeiFehlernEineMeldungStatt400() throws Exception {
        mvc.perform(json(post(PFAD + "/DOKUMENT/vorschau"), GUELTIG).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.gueltig").value(true))
                .andExpect(jsonPath("$.beispiele[0].bezeichnung").value("Angebot"))
                .andExpect(jsonPath("$.beispiele[0].nummer").value("AG-2026-7"))
                .andExpect(jsonPath("$.zaehlerErklaerung", containsString("Zählt jedes Jahr neu bei 1")));
        mvc.perform(json(post(PFAD + "/DOKUMENT/vorschau"), GUELTIG.replace("{NR}", "")).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.gueltig").value(false))
                .andExpect(jsonPath("$.meldung").isNotEmpty())
                .andExpect(jsonPath("$.naechsteNummer").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.beispiele", hasSize(0)));
        verify(einstellungen, never()).speichere(anyString(), any(), any());
    }

    @ParameterizedTest
    @WithMockUser(roles = "ADMIN")
    @ValueSource(strings = { "{NR}'; DROP TABLE projekt; --", "<script>alert(1)</script>{NR}", "../{NR}", "={NR}", "{NR}\\n", "" })
    void gefaehrlicheUndLeereMusterSind400(String muster) throws Exception {
        mvc.perform(json(put(PFAD + "/DOKUMENT"), GUELTIG.replace("{JJJJ}-{NR}", muster)).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.not(containsString("<script"))));
        mvc.perform(get(PFAD)).andExpect(jsonPath("$.regeln[1].muster").value("{JJJJ}/{MM}/{NR:5}"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void unbekannteWerteUndKaputteAnfragenSind400() throws Exception {
        for (String inhalt : List.of(GUELTIG.replace("JAHR", "WOCHE"), GUELTIG.replace("BETRIEB", "x"),
                GUELTIG.replace("MUSTER", "SQL"), GUELTIG.replace("RECHNUNG", "ERSTE_MAHNUNG"), "{\"version\":0}")) {
            mvc.perform(json(put(PFAD + "/DOKUMENT"), inhalt).with(csrf())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        mvc.perform(json(put(PFAD + "/BESTELLUNG"), GUELTIG).with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        for (String unlesbar : List.of("{kaputt", GUELTIG.replace(":7", ":\"viele\""))) {
            mvc.perform(json(put(PFAD + "/DOKUMENT"), unlesbar).with(csrf())).andExpect(status().isBadRequest());
        }
        mvc.perform(put(PFAD + "/DOKUMENT").contentType(MediaType.APPLICATION_JSON).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void protokollIstPaginiertUndNurLesbar() throws Exception {
        doReturn(new NummernProtokollSeiteDto(List.of(), 0, 50, 0)).when(einstellungen).protokoll(anyInt(), anyInt());
        mvc.perform(get(PFAD + "/protokoll?page=0&size=9999")).andExpect(status().isOk())
                .andExpect(jsonPath("$.eintraege", hasSize(0)))
                .andExpect(jsonPath("$.gesamt").value(0));
        verify(einstellungen).protokoll(0, 9999);
        mvc.perform(get(PFAD + "/protokoll?page=abc")).andExpect(status().isBadRequest());
        mvc.perform(delete(PFAD + "/protokoll").with(csrf())).andExpect(status().is4xxClientError());
        mvc.perform(delete(PFAD + "/protokoll/1").with(csrf())).andExpect(status().is4xxClientError());
    }
}
