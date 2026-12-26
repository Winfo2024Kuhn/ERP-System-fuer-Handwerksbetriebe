package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Email.EmailSignaturDto;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.example.kalkulationsprogramm.service.EmailSignaturVerwaltungService;
import org.example.kalkulationsprogramm.service.EmailSignaturVerwaltungService.Benutzer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Gespeicherte Signaturen lesen, mit echter Security-Filterkette: Anmeldung und 404 für Signaturen, die der Benutzer
 * nicht sehen darf.
 */
@WebMvcTest(controllers = EmailSignatureController.class)
@Import({ SecurityConfig.class, EmailSignatureControllerTest.EchteFilterBeans.class })
class EmailSignatureControllerTest {

    /** Echter Cloudflare-Filter: MockMvc initialisiert jeden Filter der Kette. */
    @org.springframework.boot.test.context.TestConfiguration
    static class EchteFilterBeans {
        @org.springframework.context.annotation.Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final Benutzer MAX = new Benutzer(5L, false);

    @Autowired private MockMvc mockMvc;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private EmailSignatureService service;
    @MockitoBean private EmailSignaturVerwaltungService verwaltung;

    @BeforeEach
    void setup() {
        given(verwaltung.benutzer(any())).willReturn(MAX);
    }

    // ---------- Anmeldung und Sichtbarkeit ----------

    @Test
    @DisplayName("Ohne Anmeldung kein Zugriff auf die Signaturen")
    void anonymWirdAbgewiesen() throws Exception {
        for (String pfad : List.of("default", "3/images/1")) {
            mockMvc.perform(get("/api/email/signatures/" + pfad)).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(verwaltung);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Fremde und ungültige IDs: 404 bzw. 400")
    void fremdeUndUngueltigeIds() throws Exception {
        given(verwaltung.sichtbare(anyLong(), any())).willReturn(Optional.empty());

        for (String id : List.of("7", "-1", "0", String.valueOf(Long.MAX_VALUE))) {
            mockMvc.perform(get("/api/email/signatures/" + id + "/images/3")).andExpect(status().isNotFound());
        }
        verify(service, never()).findImage(anyLong(), anyLong());
        mockMvc.perform(get("/api/email/signatures/'; DROP TABLE email_signature; --/images/1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("Frühere Endpoints zum freien Gestalten gibt es nicht mehr")
    void alteEndpointsEntfernt() throws Exception {
        mockMvc.perform(post("/api/email/signatures").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(404, 405));
        for (String pfad : List.of("3/system-default", "3/standard", "3/firmen-vorlage")) {
            mockMvc.perform(put("/api/email/signatures/" + pfad).with(csrf()))
                    .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(404, 405));
        }
        mockMvc.perform(get("/api/email/signatures/3/preview"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isEqualTo(404));
        verifyNoInteractions(verwaltung, service);
    }

    // ---------- Vorbelegung, Bilder ----------

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("GET /default reicht Parameter an den Rechte-Service (der sie bei Benutzern ignoriert)")
    void defaultSignatur() throws Exception {
        given(verwaltung.standardSignatur(MAX, 99L, null)).willReturn(Optional.of(new EmailSignaturDto(3L, "Meine", "<p>Max Mustermann</p>")));

        mockMvc.perform(get("/api/email/signatures/default").param("frontendUserId", "99"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3));
        mockMvc.perform(get("/api/email/signatures/default"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("Bilder alter Signaturen: Bild nur mit erlaubtem Typ, sonst Download – immer nosniff + Sandbox")
    void bildAuslieferungAbgesichert(@org.junit.jupiter.api.io.TempDir java.nio.file.Path ordner) throws Exception {
        java.nio.file.Path datei = java.nio.file.Files.write(ordner.resolve("bild"), new byte[] {1, 2, 3});
        org.example.kalkulationsprogramm.domain.EmailSignature sig = new org.example.kalkulationsprogramm.domain.EmailSignature();
        sig.setId(3L);
        given(verwaltung.sichtbare(eq(3L), any())).willReturn(Optional.of(sig));
        org.example.kalkulationsprogramm.domain.EmailSignatureImage png = new org.example.kalkulationsprogramm.domain.EmailSignatureImage();
        png.setContentType("image/png");
        org.example.kalkulationsprogramm.domain.EmailSignatureImage svg = new org.example.kalkulationsprogramm.domain.EmailSignatureImage();
        svg.setContentType("image/svg+xml");
        given(service.findImage(3L, 1L)).willReturn(Optional.of(png));
        given(service.findImage(3L, 2L)).willReturn(Optional.of(svg));
        given(service.resolveImagePath(any())).willReturn(Optional.of(datei));

        mockMvc.perform(get("/api/email/signatures/3/images/1"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Type", "image/png"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Security-Policy", "sandbox; default-src 'none'"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().doesNotExist("Content-Disposition"));
        mockMvc.perform(get("/api/email/signatures/3/images/2"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Type", "application/octet-stream"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Disposition", "attachment"));
    }
}
