package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.MitarbeiterSeiten;
import org.example.kalkulationsprogramm.service.MitarbeiterService;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/**
 * Mitarbeiter ändern nur Admins (echte Security-Kette). Alle anderen sehen Stammdaten, Dokumente und Notizen, auch
 * mit Lohnrecht ändern sie nichts. Dummy-Daten: Max Mustermann.
 */
@WebMvcTest(MitarbeiterController.class)
@Import({ SecurityConfig.class, MitarbeiterAendernSecurityTest.Filters.class })
class MitarbeiterAendernSecurityTest {

    private static final String MELDUNG = "Mitarbeiter ändern nur Admins. Bitte melde dich bei einem Admin.";
    private static final String LOHN = "{\"stundenlohn\":18.50,\"gueltigAb\":\"2026-01-01\"}";
    private static final String MAX = "{\"vorname\":\"Max\",\"nachname\":\"Mustermann\"}";

    @TestConfiguration
    static class Filters {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private FrontendUserProfileRepository profiles;
    @MockitoBean private MitarbeiterService service;
    @MockitoBean private MitarbeiterSeiten mitarbeiterSeiten;
    @MockitoBean private LohnZugriff lohnZugriff;

    /** Der schwierigere Fall: Lohnrecht ist da, es fehlt nur die Admin-Rolle. */
    @BeforeEach
    void mitLohnrecht() {
        given(lohnZugriff.darfLohnSehen(any())).willReturn(true);
    }

    private static List<AbstractMockHttpServletRequestBuilder<?>> schreibwege() {
        return List.of(
                post("/api/mitarbeiter").contentType(MediaType.APPLICATION_JSON).content(MAX),
                put("/api/mitarbeiter/1").contentType(MediaType.APPLICATION_JSON).content(MAX),
                delete("/api/mitarbeiter/1"),
                multipart("/api/mitarbeiter/1/dokumente")
                        .file(new MockMultipartFile("datei", "vertrag.pdf", "application/pdf", "%PDF-1.7".getBytes())),
                post("/api/mitarbeiter/1/notizen").contentType(MediaType.TEXT_PLAIN).content("Notiz"),
                delete("/api/mitarbeiter/notizen/1"),
                post("/api/mitarbeiter/1/stundenlohn-historie").contentType(MediaType.APPLICATION_JSON).content(LOHN),
                put("/api/mitarbeiter/stundenlohn-historie/2").contentType(MediaType.APPLICATION_JSON).content(LOHN),
                delete("/api/mitarbeiter/stundenlohn-historie/2"));
    }

    @Test
    @WithMockUser
    void ohneAdminAuchMitLohnrechtNichtsAenderbar() throws Exception {
        for (var anfrage : schreibwege()) {
            mvc.perform(anfrage.with(csrf())).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value(MELDUNG));
        }
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    void ohneAdminAllesAnsehbar() throws Exception {
        given(service.findById(1L)).willReturn(Optional.of(new MitarbeiterDto()));
        given(mitarbeiterSeiten.seite(anyInt(), anyInt(), any())).willReturn(new Seite<>(List.of(), 0, 0, 24));

        for (String pfad : List.of("", "/seite", "/1", "/1/dokumente", "/1/notizen", "/1/stundenlohn-historie")) {
            mvc.perform(get("/api/mitarbeiter" + pfad)).andExpect(status().isOk());
        }
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKommtDurch() throws Exception {
        for (var anfrage : schreibwege()) {
            mvc.perform(anfrage.with(csrf())).andExpect(status().is2xxSuccessful());
        }
        verify(service).delete(1L);
        verify(service).createNotiz(1L, "Notiz");
        verify(service).deleteStundenlohn(2L);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminOhneCsrf403() throws Exception {
        for (var anfrage : schreibwege()) {
            mvc.perform(anfrage).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        given(lohnZugriff.darfLohnSehen(any())).willReturn(false);
        for (var anfrage : schreibwege()) {
            mvc.perform(anfrage.with(csrf())).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(service);
    }
}
