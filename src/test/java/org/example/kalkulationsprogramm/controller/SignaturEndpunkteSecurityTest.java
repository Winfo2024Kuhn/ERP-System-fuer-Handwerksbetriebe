package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.signatur.PersonSignatur;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.service.signatur.AutomatischeMailSignaturService;
import org.example.kalkulationsprogramm.service.signatur.EigenesHtmlService;
import org.example.kalkulationsprogramm.service.signatur.FirmenstandardService;
import org.example.kalkulationsprogramm.service.signatur.PersonSignaturService;
import org.example.kalkulationsprogramm.service.signatur.SignaturKiService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** Signatur-Endpunkte mit echter Security-Filterkette: Gestalten darf nur der Admin, „Meine Signatur“ jeder für sich. */
@WebMvcTest(controllers = { SignaturVerwaltungController.class, MeineSignaturController.class })
@Import({ SecurityConfig.class, SignaturEndpunkteSecurityTest.EchteFilterBeans.class, EigenesHtmlService.class })
class SignaturEndpunkteSecurityTest {

    private static final String BASIS = "/api/email/signatures";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private FirmenstandardService firmenstandard;
    @MockitoBean private PersonSignaturService personen;
    @MockitoBean private AutomatischeMailSignaturService automatischeMails;
    @MockitoBean private SignaturKiService ki;
    @MockitoBean private EmailSignatureService signaturService;

    private int statusVon(String methode, String pfad, boolean mitCsrf) throws Exception {
        var anfrage = request(HttpMethod.valueOf(methode), BASIS + pfad).contentType(MediaType.APPLICATION_JSON).content("{}");
        return mockMvc.perform(mitCsrf ? anfrage.with(csrf()) : anfrage).andReturn().getResponse().getStatus();
    }

    @ParameterizedTest
    @CsvSource({ "GET,/firmenstandard", "PUT,/firmenstandard", "GET,/benutzer", "GET,/benutzer/5", "PUT,/benutzer/5",
            "POST,/benutzer/5/vorschau", "GET,/automatische-mails", "PUT,/automatische-mails", "POST,/eigenes-html/pruefen",
            "POST,/eigenes-html/aus-aufbau", "POST,/ki", "GET,/ki/stand" })
    @WithMockUser(roles = "USER")
    @DisplayName("Admin-Pfade: Benutzer bekommt 403")
    void benutzerGesperrt(String methode, String pfad) throws Exception {
        assertThat(statusVon(methode, pfad, true)).isEqualTo(403);
        verifyNoInteractions(firmenstandard, personen, automatischeMails, ki);
    }

    @ParameterizedTest
    @CsvSource({ "GET,/firmenstandard", "PUT,/firmenstandard", "GET,/benutzer", "PUT,/benutzer/5", "GET,/automatische-mails",
            "POST,/eigenes-html/pruefen", "POST,/ki", "GET,/ki/stand", "GET,/meine", "PUT,/meine", "POST,/meine/vorschau", "POST,/vorschau", "GET,/layouts" })
    @DisplayName("Ohne Anmeldung: 401")
    void anonym(String methode, String pfad) throws Exception {
        assertThat(statusVon(methode, pfad, true)).isEqualTo(401);
        verifyNoInteractions(firmenstandard, personen, automatischeMails, ki);
    }

    @ParameterizedTest
    @CsvSource({ "PUT,/firmenstandard", "PUT,/benutzer/5", "PUT,/automatische-mails", "POST,/ki", "PUT,/meine", "POST,/vorschau" })
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Ohne CSRF-Token: 403")
    void ohneCsrf(String methode, String pfad) throws Exception {
        assertThat(statusVon(methode, pfad, false)).isEqualTo(403);
        verifyNoInteractions(firmenstandard, personen, automatischeMails, ki);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("/meine nimmt das Profil nur aus der Anmeldung, auch wenn der Client ein anderes mitschickt")
    void meineNurEigene() throws Exception {
        given(signaturService.angemeldeteProfilId(any())).willReturn(Optional.of(5L));
        given(personen.speichern(eq(5L), any())).willReturn(new PersonSignatur(5L, true, true, true,
                new SignaturPerson("Max Mustermann", "", "", "", "", "", ""), SignaturPerson.AUTOMATISCH, "<p>x</p>"));

        mockMvc.perform(put(BASIS + "/meine?profilId=6").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"profilId\":6,\"name\":null,\"position\":\"Meister\",\"firma\":\"Fremd GmbH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profilId").value(5))
                .andExpect(jsonPath("$.vorgabe.name").value("Max Mustermann"))
                .andExpect(jsonPath("$.eigene").exists());
        verify(personen).speichern(5L, new SignaturPerson(null, "Meister", null, null, null, null, null));
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Ohne Benutzerprofil: 404 mit Meldung")
    void ohneProfil() throws Exception {
        given(signaturService.angemeldeteProfilId(any())).willReturn(Optional.empty());

        mockMvc.perform(get(BASIS + "/meine")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Benutzerprofil")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Fehler kommen als {message}: 400, 404, 409, 503; ungültige ID 400")
    void fehler() throws Exception {
        given(personen.laden(99L)).willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Diesen Benutzer gibt es nicht."));
        given(personen.speichern(any(), any())).willThrow(new UngueltigeEingabeException("Der Name ist zu lang."));
        given(firmenstandard.speichern(any(), any())).willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Jemand anders war schneller."));
        given(ki.gestalte(any())).willThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Keine KI."));

        mockMvc.perform(get(BASIS + "/benutzer/99")).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Diesen Benutzer gibt es nicht."));
        mockMvc.perform(put(BASIS + "/benutzer/5").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Der Name ist zu lang."));
        mockMvc.perform(put(BASIS + "/firmenstandard").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("Jemand anders war schneller."));
        mockMvc.perform(post(BASIS + "/ki").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.message").value("Keine KI."));
        mockMvc.perform(get(BASIS + "/benutzer/1' OR '1'='1")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Vorschau: Skripte in Feldern werden harmloser Text")
    void vorschauXss() throws Exception {
        mockMvc.perform(post(BASIS + "/vorschau").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"daten\":{\"vorlage\":\"kompakt\",\"name\":\"<script>alert(1)</script>\",\"firma\":\"'; DROP TABLE x; --\",\"website\":\"javascript:alert(1)\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.html").value(containsString("&lt;script&gt;")))
                .andExpect(jsonPath("$.html").value(not(containsString("<script"))))
                .andExpect(jsonPath("$.html").value(not(containsString("href=\"javascript"))));
        mockMvc.perform(post(BASIS + "/vorschau").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Fünf Aufbauten mit Beispielbildern")
    void layouts() throws Exception {
        mockMvc.perform(get(BASIS + "/layouts")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].id").value("klassisch-foto"))
                .andExpect(jsonPath("$[0].html").value(containsString("Max Mustermann")))
                .andExpect(jsonPath("$[0].html").value(containsString("data:image/png")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Eigenes HTML: prüfen meldet Entferntes, Vorlage aus Aufbau hat Platzhalter")
    void eigenesHtml() throws Exception {
        mockMvc.perform(post(BASIS + "/eigenes-html/pruefen").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"html\":\"<p>{{NAME}}</p><script>alert(1)</script>\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.html").value("<p>{{NAME}}</p>"))
                .andExpect(jsonPath("$.hinweise[0]").value("Skripte wurden entfernt."));
        mockMvc.perform(post(BASIS + "/eigenes-html/pruefen").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
        mockMvc.perform(post(BASIS + "/eigenes-html/aus-aufbau").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"daten\":{\"vorlage\":\"kompakt\",\"name\":\"Max Mustermann\"}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.html").value(containsString("{{NAME}}")))
                .andExpect(jsonPath("$.html").value(not(containsString("Mustermann"))));
    }
}
