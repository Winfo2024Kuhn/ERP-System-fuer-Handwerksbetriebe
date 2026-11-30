package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.BwaAendernRequest;
import org.example.kalkulationsprogramm.dto.BwaHandRequest;
import org.example.kalkulationsprogramm.dto.BwaPositionDto;
import org.example.kalkulationsprogramm.dto.BwaPositionRequest;
import org.example.kalkulationsprogramm.dto.BwaUploadDto;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.bwa.BwaHochladenService;
import org.example.kalkulationsprogramm.service.bwa.BwaPositionService;
import org.example.kalkulationsprogramm.service.bwa.BwaService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** BWA-Endpunkte: nur Admins, CSRF, 404/400 sauber getrennt. Erfundene Daten. */
@WebMvcTest(BwaController.class)
@Import({SecurityConfig.class, BwaControllerTest.Filters.class})
class BwaControllerTest {

    private static final String SQL = "'; DROP TABLE bwa_upload; --";
    private static final String XSS = "<script>alert(1)</script>";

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
    @MockitoBean private BwaService bwaService;
    @MockitoBean private BwaHochladenService hochladenService;
    @MockitoBean private BwaPositionService positionService;

    @TempDir Path ordner;

    private static BwaUploadDto dto(long id) {
        BwaUploadDto dto = new BwaUploadDto();
        dto.setId(id);
        dto.setJahr(2026);
        dto.setMonat(9);
        return dto;
    }

    @Test
    void ohneAnmeldung401() throws Exception {
        mvc.perform(get("/api/bwa/jahr/2026")).andExpect(status().isUnauthorized());
        verifyNoInteractions(bwaService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void nichtAdminBekommt403AuchBeimLesen() throws Exception {
        mvc.perform(get("/api/bwa/jahre")).andExpect(status().isForbidden());
        mvc.perform(get("/api/bwa/jahr/2026")).andExpect(status().isForbidden());
        mvc.perform(get("/api/bwa/7")).andExpect(status().isForbidden());
        mvc.perform(get("/api/bwa/7/pdf")).andExpect(status().isForbidden());
        mvc.perform(post("/api/bwa/hand").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"jahr\":2026,\"monat\":9}")).andExpect(status().isForbidden());
        verifyNoInteractions(bwaService, hochladenService, positionService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ohneCsrf403() throws Exception {
        mvc.perform(post("/api/bwa/hand").contentType(MediaType.APPLICATION_JSON)
                .content("{\"jahr\":2026,\"monat\":9}")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/bwa/7")).andExpect(status().isForbidden());
        verifyNoInteractions(bwaService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void listeUndDetail() throws Exception {
        when(bwaService.jahre()).thenReturn(List.of(2026, 2025));
        when(bwaService.fuerJahr(2026)).thenReturn(List.of(dto(7)));
        when(bwaService.mitZeilen(7L)).thenReturn(dto(7));

        mvc.perform(get("/api/bwa/jahre")).andExpect(status().isOk()).andExpect(jsonPath("$[0]").value(2026));
        mvc.perform(get("/api/bwa/jahr/2026")).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(7));
        mvc.perform(get("/api/bwa/7")).andExpect(status().isOk()).andExpect(jsonPath("$.monat").value(9));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ungueltigeIdsUndJahre400() throws Exception {
        for (String id : List.of("0", "-1", SQL)) {
            mvc.perform(get("/api/bwa/" + id)).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/bwa/jahr/1999")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/bwa/jahr/abc")).andExpect(status().isBadRequest());
        verifyNoInteractions(bwaService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void unbekannteBwa404() throws Exception {
        when(bwaService.mitZeilen(Long.MAX_VALUE))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese BWA gibt es nicht."));
        mvc.perform(get("/api/bwa/" + Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Diese BWA gibt es nicht."));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void pdfInlineMitSicheremDateinamen() throws Exception {
        Path pdf = Files.write(ordner.resolve("x.pdf"), "%PDF-1.7".getBytes());
        when(bwaService.pdf(7L)).thenReturn(Optional.of(new BwaService.PdfDatei(pdf, "Summen \"und\" Salden.pdf")));

        mvc.perform(get("/api/bwa/7/pdf"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.startsWith("inline;")));
        mvc.perform(get("/api/bwa/7/pdf").param("download", "true"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.startsWith("attachment;")));

        when(bwaService.pdf(8L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/bwa/8/pdf")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void hochladen201() throws Exception {
        MockMultipartFile datei = new MockMultipartFile("datei", "susa.pdf", "application/pdf", "%PDF-1.7".getBytes());
        when(hochladenService.hochladen(any(), eq(2026), isNull())).thenReturn(dto(11));

        mvc.perform(multipart("/api/bwa/hochladen").file(datei).param("jahr", "2026").with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void hochladenMeldungKommtDurch() throws Exception {
        MockMultipartFile datei = new MockMultipartFile("datei", "virus.exe", "application/pdf", "MZ".getBytes());
        when(hochladenService.hochladen(any(), any(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte eine PDF-Datei hochladen."));

        mvc.perform(multipart("/api/bwa/hochladen").file(datei).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte eine PDF-Datei hochladen."));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void handAnlegenUndAendern() throws Exception {
        when(bwaService.legeVonHandAn(new BwaHandRequest(2026, 9))).thenReturn(dto(12));
        mvc.perform(post("/api/bwa/hand").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jahr\":2026,\"monat\":9}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(12));

        when(bwaService.aendere(7L, new BwaAendernRequest(2026, null, "AUSWERTUNG"))).thenReturn(dto(7));
        mvc.perform(put("/api/bwa/7").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jahr\":2026,\"monat\":null,\"dokumentArt\":\"AUSWERTUNG\"}"))
                .andExpect(status().isOk());

        when(bwaService.aendere(eq(7L), eq(new BwaAendernRequest(2026, 9, XSS))))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte eine gültige Art wählen."));
        mvc.perform(put("/api/bwa/7").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jahr\":2026,\"monat\":9,\"dokumentArt\":\"<script>alert(1)</script>\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte eine gültige Art wählen."));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void neuLesenUndLoeschen() throws Exception {
        when(hochladenService.neuLesen(7L)).thenReturn(dto(7));
        mvc.perform(post("/api/bwa/7/neu-lesen").with(csrf())).andExpect(status().isOk());

        mvc.perform(delete("/api/bwa/7").with(csrf())).andExpect(status().isNoContent());
        verify(bwaService).loesche(7L);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void zeilenAnlegenAendernLoeschen() throws Exception {
        BwaPositionDto zeile = new BwaPositionDto();
        zeile.setId(70L);
        when(positionService.anlegen(eq(7L), any(BwaPositionRequest.class))).thenReturn(zeile);
        when(positionService.aendern(eq(7L), eq(70L), any(BwaPositionRequest.class))).thenReturn(zeile);
        String body = "{\"kontonummer\":\"4360\",\"bezeichnung\":\"" + SQL + "\",\"betragMonat\":null,"
                + "\"betragKumuliert\":1200.00,\"kostengruppe\":\"VERSICHERUNG_BEITRAG\"}";

        mvc.perform(post("/api/bwa/7/positionen").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(70));
        mvc.perform(put("/api/bwa/7/positionen/70").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/bwa/7/positionen/70").with(csrf())).andExpect(status().isNoContent());
        verify(positionService).loeschen(7L, 70L);

        mvc.perform(delete("/api/bwa/7/positionen/0").with(csrf())).andExpect(status().isBadRequest());
        verify(positionService, never()).loeschen(anyLong(), eq(0L));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void kaputtesJson400() throws Exception {
        mvc.perform(post("/api/bwa/hand").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{kaputt"))
                .andExpect(status().isBadRequest());
        verify(bwaService, never()).legeVonHandAn(any());
    }
}
