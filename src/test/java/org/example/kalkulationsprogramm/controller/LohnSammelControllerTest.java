package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.dto.LohnSammelVorschlagDto;
import org.example.kalkulationsprogramm.dto.LohnSammelVorschlagDto.Zuordnung;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.lohn.LohnSammelAblage;
import org.example.kalkulationsprogramm.service.lohn.LohnSammelVorschlag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/**
 * „Sammel-PDF zuordnen“: Statuscodes, Felder und Meldungen. Rechte prüft {@link LohnabrechnungSecurityTest}.
 * Dummy-Daten: Max Mustermann, Erika Musterfrau.
 */
@WebMvcTest(LohnSammelController.class)
@AutoConfigureMockMvc(addFilters = false)
class LohnSammelControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private LohnSammelVorschlag vorschlag;
    @MockitoBean private LohnSammelAblage ablage;

    private static final MockMultipartFile PDF =
            new MockMultipartFile("datei", "Sammel November.pdf", "application/pdf", "%PDF-1.7".getBytes());

    private static final String ZUORDNUNGEN = "[{\"mitarbeiterId\": 7, \"seiten\": \"1\", \"bruttolohn\": 2879.80}]";

    @Test
    void vorschlag200MitAllenFeldern() throws Exception {
        when(vorschlag.vorschlag(any(), eq(2026), eq(11))).thenReturn(new LohnSammelVorschlagDto(true, 12, 11, 2026,
                null, List.of(
                        new Zuordnung(7L, "Max Mustermann", "1", new BigDecimal("2879.80"), false),
                        new Zuordnung(null, "Erika Musterfrau", "2-3", new BigDecimal("603.00"), true))));

        mvc.perform(multipart("/api/lohnabrechnungen/sammel/vorschlag").file(PDF)
                        .param("jahr", "2026").param("monat", "11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kiVerfuegbar").value(true))
                .andExpect(jsonPath("$.seitenGesamt").value(12))
                .andExpect(jsonPath("$.monat").value(11))
                .andExpect(jsonPath("$.jahr").value(2026))
                .andExpect(jsonPath("$.hinweis").isEmpty())
                .andExpect(jsonPath("$.zuordnungen[0].mitarbeiterId").value(7))
                .andExpect(jsonPath("$.zuordnungen[0].gefundenerName").value("Max Mustermann"))
                .andExpect(jsonPath("$.zuordnungen[0].seiten").value("1"))
                .andExpect(jsonPath("$.zuordnungen[0].bruttolohn").value(2879.80))
                .andExpect(jsonPath("$.zuordnungen[0].schonVorhanden").value(false))
                .andExpect(jsonPath("$.zuordnungen[1].mitarbeiterId").isEmpty())
                .andExpect(jsonPath("$.zuordnungen[1].schonVorhanden").value(true));
    }

    @Test
    void vorschlagOhneMonatUndFehler400() throws Exception {
        when(vorschlag.vorschlag(any(), isNull(), isNull()))
                .thenThrow(new UngueltigeEingabeException("Bitte eine PDF-Datei auswählen."));

        mvc.perform(multipart("/api/lohnabrechnungen/sammel/vorschlag"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte eine PDF-Datei auswählen."));
        mvc.perform(multipart("/api/lohnabrechnungen/sammel/vorschlag").file(PDF)
                        .param("monat", "<script>alert(1)</script>"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ablegen201MitAllenAbrechnungen() throws Exception {
        LohnabrechnungDto max = new LohnabrechnungDto();
        max.setId(100L);
        max.setMitarbeiterId(7L);
        max.setMitarbeiterName("Max Mustermann");
        max.setStatus("VON_HAND");
        max.setHatPdf(true);
        when(ablage.ablegen(any(), eq(2026), eq(11), eq(ZUORDNUNGEN))).thenReturn(List.of(max));

        mvc.perform(multipart("/api/lohnabrechnungen/sammel").file(PDF).param("jahr", "2026").param("monat", "11")
                        .param("zuordnungen", ZUORDNUNGEN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].id").value(100))
                .andExpect(jsonPath("$[0].status").value("VON_HAND"))
                .andExpect(jsonPath("$[0].anzahlFassungen").value(0));
        verify(ablage).ablegen(any(), eq(2026), eq(11), eq(ZUORDNUNGEN));
    }

    @Test
    void ablegenFehler400404Und409AlsMessage() throws Exception {
        when(ablage.ablegen(any(), any(), any(), any()))
                .thenThrow(new UngueltigeEingabeException("Seite 3 ist zwei Mitarbeitern zugeordnet."))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Mitarbeiter nicht gefunden."))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                        "Für Max Mustermann und Erika Musterfrau gibt es im November 2026 schon eine Lohnabrechnung."));

        mvc.perform(multipart("/api/lohnabrechnungen/sammel").file(PDF).param("jahr", "2026").param("monat", "11")
                        .param("zuordnungen", ZUORDNUNGEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Seite 3 ist zwei Mitarbeitern zugeordnet."));
        mvc.perform(multipart("/api/lohnabrechnungen/sammel").file(PDF).param("jahr", "2026").param("monat", "11")
                        .param("zuordnungen", ZUORDNUNGEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Mitarbeiter nicht gefunden."));
        mvc.perform(multipart("/api/lohnabrechnungen/sammel").file(PDF).param("jahr", "2026").param("monat", "11")
                        .param("zuordnungen", ZUORDNUNGEN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "Für Max Mustermann und Erika Musterfrau gibt es im November 2026 schon eine Lohnabrechnung."));
    }

    @Test
    void ablegenUngueltigesJahrSqlInjection400() throws Exception {
        mvc.perform(multipart("/api/lohnabrechnungen/sammel").file(PDF)
                        .param("jahr", "'; DROP TABLE lohnabrechnung; --").param("monat", "11")
                        .param("zuordnungen", ZUORDNUNGEN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(ablage);
    }
}
