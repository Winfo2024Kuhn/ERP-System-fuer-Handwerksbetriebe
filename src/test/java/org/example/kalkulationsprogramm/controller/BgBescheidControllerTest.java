package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBeitragsJahrDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidFassungDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBescheidVorschlagDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.EmailAbsenderService;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBeitraegeUebersicht;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBescheidAnzeige;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBescheidFassungen;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBescheidSpeichern;
import org.example.kalkulationsprogramm.service.bgbescheid.BgBescheidVorschlag;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;
import org.example.kalkulationsprogramm.service.pdf.AbgelegtePdf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/**
 * BG-Beitrag laut Bescheid: nur Admins (Admin-Zeile {@code /api/firma/**}), CSRF, Statuscodes, Felder.
 * Dummy-Daten.
 */
@WebMvcTest(controllers = BgBescheidController.class)
@Import({ SecurityConfig.class, BgBescheidControllerTest.EchteFilterBeans.class })
class BgBescheidControllerTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private BgBeitraegeUebersicht uebersicht;
    @MockitoBean private BgBescheidSpeichern speichern;
    @MockitoBean private BgBescheidFassungen fassungen;
    @MockitoBean private BgBescheidAnzeige anzeige;
    @MockitoBean private BgBescheidVorschlag vorschlag;
    @MockitoBean private EmailAbsenderService emailAbsenderService;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;

    @TempDir Path ordner;

    private static final MockMultipartFile PDF =
            new MockMultipartFile("datei", "BGHM-Bescheid-2025.pdf", "application/pdf", "%PDF-1.7".getBytes());

    private static BgBescheidDto bescheid(long fassungen) {
        return new BgBescheidDto(7L, 2025, new BigDecimal("3786.00"), new BigDecimal("176900.00"),
                new BigDecimal("2.1402"), "BGHM-Bescheid-2025.pdf", LocalDateTime.of(2026, 4, 12, 9, 30),
                LocalDateTime.of(2026, 4, 12, 9, 30), "Max Mustermann", fassungen);
    }

    // ==================== Rechte ====================

    @Test
    void ohneAnmeldung401() throws Exception {
        mvc.perform(get("/api/firma/bg-beitraege")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/firma/bg-beitraege/2025")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/firma/bg-satz")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/firma/bg-bescheide/7/pdf")).andExpect(status().isUnauthorized());
        verifyNoInteractions(uebersicht, anzeige);
    }

    @Test
    @WithMockUser(roles = "USER")
    void nichtAdminBekommt403() throws Exception {
        mvc.perform(get("/api/firma/bg-beitraege")).andExpect(status().isForbidden());
        mvc.perform(get("/api/firma/bg-beitraege/2025")).andExpect(status().isForbidden());
        mvc.perform(get("/api/firma/bg-satz")).andExpect(status().isForbidden());
        mvc.perform(get("/api/firma/bg-bescheide/7/pdf")).andExpect(status().isForbidden());
        mvc.perform(get("/api/firma/bg-bescheide/7/fassungen")).andExpect(status().isForbidden());
        mvc.perform(get("/api/firma/bg-bescheide/fassungen/3/pdf")).andExpect(status().isForbidden());
        mvc.perform(multipart("/api/firma/bg-bescheide").file(PDF).param("jahr", "2025").with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(multipart(HttpMethod.PUT, "/api/firma/bg-bescheide/7").param("jahr", "2025").with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/firma/bg-bescheide/vorschlag").file(PDF).with(csrf()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(uebersicht, speichern, fassungen, anzeige, vorschlag);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void schreibenOhneCsrf403() throws Exception {
        mvc.perform(multipart("/api/firma/bg-bescheide").file(PDF).param("jahr", "2025"))
                .andExpect(status().isForbidden());
        mvc.perform(multipart(HttpMethod.PUT, "/api/firma/bg-bescheide/7").param("jahr", "2025"))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/firma/bg-bescheide/vorschlag").file(PDF)).andExpect(status().isForbidden());
        verifyNoInteractions(speichern, vorschlag);
    }

    // ==================== Übersicht ====================

    @Test
    @WithMockUser(roles = "ADMIN")
    void jahreAlsStandardSeite() throws Exception {
        when(uebersicht.seite(0, 10)).thenReturn(new Seite<>(
                List.of(new BgBeitragsJahrDto(2025, new BigDecimal("176900.00"), new BigDecimal("1.85"),
                        new BigDecimal("3272.65"), bescheid(0))), 4, 0, 10));

        mvc.perform(get("/api/firma/bg-beitraege"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gesamt").value(4))
                .andExpect(jsonPath("$.seite").value(0))
                .andExpect(jsonPath("$.seitenGroesse").value(10))
                .andExpect(jsonPath("$.kalkulationssatz").doesNotExist())
                .andExpect(jsonPath("$.eintraege[0].jahr").value(2025))
                .andExpect(jsonPath("$.eintraege[0].lohnsummeErp").value(176900.00))
                .andExpect(jsonPath("$.eintraege[0].hochgerechnetProzent").value(1.85))
                .andExpect(jsonPath("$.eintraege[0].hochgerechnetBeitrag").value(3272.65))
                .andExpect(jsonPath("$.eintraege[0].bescheid.id").value(7))
                .andExpect(jsonPath("$.eintraege[0].bescheid.satzProzent").value(2.1402))
                .andExpect(jsonPath("$.eintraege[0].bescheid.pdfName").value("BGHM-Bescheid-2025.pdf"))
                .andExpect(jsonPath("$.eintraege[0].bescheid.eingetragenAm").value("2026-04-12T09:30:00"))
                .andExpect(jsonPath("$.eintraege[0].bescheid.anzahlFassungen").value(0));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void seitenParameterHeissenSeiteUndGroesse() throws Exception {
        when(uebersicht.seite(anyInt(), anyInt())).thenReturn(new Seite<>(List.of(), 0, 0, 30));

        mvc.perform(get("/api/firma/bg-beitraege").param("seite", "-1").param("groesse", "100000"))
                .andExpect(status().isOk());
        verify(uebersicht).seite(-1, 100000);
        mvc.perform(get("/api/firma/bg-beitraege").param("seite", "'; DROP TABLE x; --"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void kalkulationssatzEinzeln() throws Exception {
        when(uebersicht.kalkulationssatz()).thenReturn(BgSatzHerkunft.bescheid(new BigDecimal("2.1402"), 2025));

        mvc.perform(get("/api/firma/bg-satz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prozent").value(2.1402))
                .andExpect(jsonPath("$.quelle").value("BESCHEID"))
                .andExpect(jsonPath("$.bescheidJahr").value(2025))
                .andExpect(jsonPath("$.gewerkName").isEmpty());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void einJahr() throws Exception {
        when(uebersicht.jahr("2019")).thenReturn(new BgBeitragsJahrDto(2019, new BigDecimal("0.00"),
                new BigDecimal("1.85"), new BigDecimal("0.00"), null));

        mvc.perform(get("/api/firma/bg-beitraege/2019"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jahr").value(2019))
                .andExpect(jsonPath("$.lohnsummeErp").value(0.00))
                .andExpect(jsonPath("$.hochgerechnetProzent").value(1.85))
                .andExpect(jsonPath("$.hochgerechnetBeitrag").value(0.00))
                .andExpect(jsonPath("$.bescheid").isEmpty());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void einJahrAusserhalbGibt400MitMeldung() throws Exception {
        when(uebersicht.jahr(any())).thenThrow(
                new UngueltigeEingabeException("Bitte ein Jahr zwischen 2000 und 2027 angeben."));

        for (String jahr : new String[] { "1999", "abc", "1 OR 1=1" }) {
            mvc.perform(get("/api/firma/bg-beitraege/{jahr}", jahr))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte ein Jahr zwischen 2000 und 2027 angeben."));
        }
        // Angriffs-Text im Pfad: nie 200/500 – 400 vom Dienst bzw. der Firewall (Semikolon), 404 bei Schrägstrich
        for (String jahr : new String[] { "<script>alert(1)", "'; DROP TABLE x; --", "<script></script>" }) {
            mvc.perform(get("/api/firma/bg-beitraege/{jahr}", jahr)).andExpect(status().is4xxClientError());
        }
    }

    // ==================== Eintragen und Ändern ====================

    @Test
    @WithMockUser(roles = "ADMIN")
    void eintragenGibt201() throws Exception {
        when(speichern.eintragen(eq("2025"), eq("3786.00"), eq("176900.00"), any(), eq("user"))).thenReturn(bescheid(1));

        mvc.perform(multipart("/api/firma/bg-bescheide").file(PDF).param("jahr", "2025")
                        .param("beitrag", "3786.00").param("lohnsumme", "176900.00").with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.beitrag").value(3786.00))
                .andExpect(jsonPath("$.anzahlFassungen").value(1))
                .andExpect(jsonPath("$.geaendertVon").value("Max Mustermann"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void eingabefehlerGeben400MitMeldung() throws Exception {
        when(speichern.eintragen(any(), any(), any(), isNull(), any()))
                .thenThrow(new UngueltigeEingabeException("Bitte den Bescheid als PDF anhängen."));

        mvc.perform(multipart("/api/firma/bg-bescheide").param("jahr", "<script>alert(1)</script>")
                        .param("beitrag", "'; DROP TABLE bg_beitragsbescheid; --").with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte den Bescheid als PDF anhängen."));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void aendernMitUndOhnePdf() throws Exception {
        when(speichern.aendern(eq(7L), eq("2025"), eq("3786.00"), eq("176900.00"), isNull(), eq("user"))).thenReturn(bescheid(1));
        when(speichern.aendern(eq(7L), eq("2025"), eq("3786.00"), eq("176900.00"), any(MockMultipartFile.class), eq("user")))
                .thenReturn(bescheid(2));

        mvc.perform(multipart(HttpMethod.PUT, "/api/firma/bg-bescheide/7").param("jahr", "2025")
                        .param("beitrag", "3786.00").param("lohnsumme", "176900.00").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anzahlFassungen").value(1));
        mvc.perform(multipart(HttpMethod.PUT, "/api/firma/bg-bescheide/7").file(PDF).param("jahr", "2025")
                        .param("beitrag", "3786.00").param("lohnsumme", "176900.00").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anzahlFassungen").value(2));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ungueltigeIds() throws Exception {
        when(speichern.aendern(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Bescheid nicht gefunden."));

        for (String id : new String[] { "0", "-1", String.valueOf(Long.MAX_VALUE) }) {
            mvc.perform(multipart(HttpMethod.PUT, "/api/firma/bg-bescheide/" + id).param("jahr", "2025").with(csrf()))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/firma/bg-bescheide/" + id + "/pdf")).andExpect(status().isNotFound());
            mvc.perform(get("/api/firma/bg-bescheide/fassungen/" + id + "/pdf")).andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/firma/bg-bescheide/abc/pdf")).andExpect(status().isBadRequest());
    }

    // ==================== PDFs und Fassungen ====================

    @Test
    @WithMockUser(roles = "ADMIN")
    void pdfInlineOhneZwischenspeicher() throws Exception {
        Path datei = Files.write(ordner.resolve("x.pdf"), "%PDF-1.7".getBytes());
        when(anzeige.pdf(7L)).thenReturn(Optional.of(new AbgelegtePdf(datei, "BGHM Bescheid 2025.pdf")));
        when(fassungen.pdf(3L)).thenReturn(Optional.of(new AbgelegtePdf(datei, "alt.pdf")));

        mvc.perform(get("/api/firma/bg-bescheide/7/pdf"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")))
                .andExpect(header().string("Cache-Control", "no-cache, private"));
        mvc.perform(get("/api/firma/bg-bescheide/fassungen/3/pdf"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache, private"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void fassungenSeitenweise() throws Exception {
        when(fassungen.seite(7L, 0, 10)).thenReturn(new Seite<>(List.of(
                new BgBescheidFassungDto(3L, 2025, new BigDecimal("3650.00"), new BigDecimal("176900.00"),
                        new BigDecimal("2.0633"), "alt.pdf", LocalDateTime.of(2026, 6, 1, 10, 0),
                        "Erika Musterfrau")), 1, 0, 10));

        mvc.perform(get("/api/firma/bg-bescheide/7/fassungen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gesamt").value(1))
                .andExpect(jsonPath("$.eintraege[0].id").value(3))
                .andExpect(jsonPath("$.eintraege[0].satzProzent").value(2.0633))
                .andExpect(jsonPath("$.eintraege[0].pdfName").value("alt.pdf"))
                .andExpect(jsonPath("$.eintraege[0].ersetztAm").value("2026-06-01T10:00:00"))
                .andExpect(jsonPath("$.eintraege[0].ersetztVon").value("Erika Musterfrau"));

        when(fassungen.seite(7L, 2, 5)).thenReturn(new Seite<>(List.of(), 1, 2, 5));
        mvc.perform(get("/api/firma/bg-bescheide/7/fassungen").param("seite", "2").param("groesse", "5"))
                .andExpect(status().isOk());
        verify(fassungen).seite(7L, 2, 5);
    }

    // ==================== KI-Vorschlag ====================

    @Test
    @WithMockUser(roles = "ADMIN")
    void vorschlagImmer200() throws Exception {
        when(vorschlag.vorschlag(any())).thenReturn(new BgBescheidVorschlagDto(true, 2025,
                new BigDecimal("3786.00"), new BigDecimal("176900.00"), null));

        mvc.perform(multipart("/api/firma/bg-bescheide/vorschlag").file(PDF).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kiVerfuegbar").value(true))
                .andExpect(jsonPath("$.jahr").value(2025))
                .andExpect(jsonPath("$.beitrag").value(3786.00))
                .andExpect(jsonPath("$.lohnsumme").value(176900.00))
                .andExpect(jsonPath("$.hinweis").isEmpty());
    }
}
