package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.kalkulationsprogramm.service.baustellenblatt.BaustellenblattPdf;
import org.example.kalkulationsprogramm.service.baustellenblatt.BaustellenblattPdfService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** MockMvc-Tests für {@link BaustellenblattController}: Antwort-Kopfzeilen und 404 als {@code {message}}. */
@WebMvcTest(BaustellenblattController.class)
@AutoConfigureMockMvc(addFilters = false)
class BaustellenblattControllerTest {

    private static final byte[] PDF = "%PDF-1.7 test".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BaustellenblattPdfService service;

    @Test
    void projektBlattWirdInlineOhneCacheAusgeliefert() throws Exception {
        given(service.fuerProjekt(5L)).willReturn(new BaustellenblattPdf(PDF, "Baustellenblatt_2026-118.pdf"));

        mockMvc.perform(get("/api/projekte/5/baustellenblatt.pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "inline; filename=\"Baustellenblatt_2026-118.pdf\""))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(PDF));
    }

    @Test
    void anfrageBlattWirdInlineOhneCacheAusgeliefert() throws Exception {
        given(service.fuerAnfrage(77L)).willReturn(new BaustellenblattPdf(PDF, "Baustellenblatt_Anfrage_77.pdf"));

        mockMvc.perform(get("/api/anfragen/77/baustellenblatt.pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "inline; filename=\"Baustellenblatt_Anfrage_77.pdf\""))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "9223372036854775807"})
    void unbekanntesProjektGibt404MitMeldung(String id) throws Exception {
        given(service.fuerProjekt(anyLong()))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Projekt nicht gefunden."));

        mockMvc.perform(get("/api/projekte/" + id + "/baustellenblatt.pdf"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Projekt nicht gefunden."));
    }

    @Test
    void unbekannteAnfrageGibt404MitMeldung() throws Exception {
        given(service.fuerAnfrage(anyLong()))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Anfrage nicht gefunden."));

        mockMvc.perform(get("/api/anfragen/404/baustellenblatt.pdf"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Anfrage nicht gefunden."));
    }

    /** Ein „/“ in der ID (z. B. „&lt;/script&gt;“) passt auf keinen Pfad: dann 404, ebenfalls ohne Service. */
    @Test
    void xssAlsIdErreichtDenServiceNie() throws Exception {
        mockMvc.perform(get("/api/projekte/{id}/baustellenblatt.pdf", "<script>alert(1)</script>"))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(get("/api/anfragen/{id}/baustellenblatt.pdf", "<script>alert(1)</script>"))
                .andExpect(status().is4xxClientError());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "'; DROP TABLE projekt; --", "<script>"})
    void ungueltigeIdGibt400OhneServiceAufruf(String id) throws Exception {
        mockMvc.perform(get("/api/projekte/{id}/baustellenblatt.pdf", id))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/anfragen/{id}/baustellenblatt.pdf", id))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
