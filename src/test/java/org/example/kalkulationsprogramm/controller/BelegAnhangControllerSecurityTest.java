package org.example.kalkulationsprogramm.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.service.beleg.BelegAnhaenge;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Answers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** Anhänge am Beleg: Anmeldung, CSRF, Belegrechte, sichere Auslieferung. Nur Dummy-Daten. */
@WebMvcTest(controllers = BelegAnhangController.class)
@Import({SecurityConfig.class, BelegAnhangControllerSecurityTest.EchteFilterBeans.class})
class BelegAnhangControllerSecurityTest {

    private static final String ANHAENGE = "/api/buchhaltung/belege/5/anhaenge";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @TempDir private Path ordner;
    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private BelegAnhaenge anhaenge;
    @MockitoBean(answers = Answers.CALLS_REAL_METHODS) private BelegZugriff zugriff;
    private final MockMultipartFile foto = new MockMultipartFile("datei", "quittung.jpg", "image/jpeg", new byte[] {1});
    private Mitarbeiter max;

    @BeforeEach
    void maxMustermann() {
        max = new Mitarbeiter();
        max.setId(7L);
        doReturn(max).when(zugriff).aufrufer(any(), any());
        doReturn(true).when(zugriff).darfSehen(max);
        doReturn(true).when(zugriff).darfScannen(max);
    }

    @Test
    void ohneAnmeldung_401() throws Exception {
        mvc.perform(multipart(ANHAENGE).file(foto).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(get(ANHAENGE + "/1")).andExpect(status().isUnauthorized());
        verifyNoInteractions(anhaenge);
    }

    @Test
    @WithMockUser
    void ohneCsrfOderOhneRecht_403() throws Exception {
        mvc.perform(multipart(ANHAENGE).file(foto)).andExpect(status().isForbidden());
        doReturn(false).when(zugriff).darfScannen(max);
        doReturn(false).when(zugriff).darfSehen(max);
        mvc.perform(multipart(ANHAENGE).file(foto).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get(ANHAENGE + "/1")).andExpect(status().isForbidden());
        verifyNoInteractions(anhaenge);
    }

    @Test
    @WithMockUser
    void anhaengen_antwortUndFehler() throws Exception {
        given(anhaenge.haengeAn(eq(5L), any(), eq(max))).willReturn(Optional.of(new BelegDto.Anhang(3L, "quittung.jpg",
                "image/jpeg", LocalDateTime.of(2026, 12, 28, 10, 0))));
        mvc.perform(multipart(ANHAENGE).file(foto).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3)).andExpect(jsonPath("$.dateiname").value("quittung.jpg"))
                .andExpect(jsonPath("$.mimeType").value("image/jpeg"))
                .andExpect(jsonPath("$.hochgeladenAm").value(startsWith("2026-12-28T10:00")));

        given(anhaenge.haengeAn(eq(5L), any(), any())).willThrow(new IllegalArgumentException("Dateityp nicht erlaubt."));
        mvc.perform(multipart(ANHAENGE).file(foto).with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Dateityp nicht erlaubt."));

        org.mockito.Mockito.reset(anhaenge);
        given(anhaenge.haengeAn(eq(5L), any(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Höchstens 10 Dateien."));
        mvc.perform(multipart(ANHAENGE).file(foto).with(csrf())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Höchstens 10 Dateien."));
    }

    @Test
    @WithMockUser
    void unbekanntOderUngueltig() throws Exception {
        given(anhaenge.haengeAn(any(), any(), any())).willReturn(Optional.empty());
        given(anhaenge.datei(any(), any())).willReturn(Optional.empty());
        mvc.perform(multipart(ANHAENGE).file(foto).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get(ANHAENGE + "/999999999")).andExpect(status().isNotFound());
        mvc.perform(get(ANHAENGE + "/1' OR '1'='1")).andExpect(status().isBadRequest());
        mvc.perform(get(ANHAENGE + "/abc")).andExpect(status().isBadRequest());
        // Löschen gibt es bewusst nicht.
        mvc.perform(delete(ANHAENGE + "/1").with(csrf())).andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser
    void ausliefern_bildInline_anderesNurAlsDownload() throws Exception {
        Path datei = Files.write(ordner.resolve("a.bin"), new byte[] {1, 2});
        given(anhaenge.datei(5L, 1L)).willReturn(Optional.of(
                new BelegAnhaenge.Datei(datei, "image/jpeg", "quittung\r\nX-Boese: 1.jpg")));
        mvc.perform(get(ANHAENGE + "/1")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("Content-Disposition", startsWith("inline")))
                .andExpect(header().string("Content-Disposition", not(containsString("\n"))))
                .andExpect(header().doesNotExist("X-Boese"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        given(anhaenge.datei(5L, 2L)).willReturn(Optional.of(
                new BelegAnhaenge.Datei(datei, "image/svg+xml", "boese.svg")));
        mvc.perform(get(ANHAENGE + "/2")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/octet-stream"))
                .andExpect(header().string("Content-Disposition", startsWith("attachment")));
    }
}
