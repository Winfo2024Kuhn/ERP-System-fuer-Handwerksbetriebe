package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ProjektZeugnisse;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ZeileEingabe;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.zeugnis.LagerZeugnisse;
import org.example.kalkulationsprogramm.service.zeugnis.ProjektZeugnisOrdner;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisAnsicht;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisAufteilen;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisEntscheiden;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisPdf;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZeilenVonHand;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZugriff;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

/** Rechte, Grenzen und Fehlermeldungen von {@code /api/werkstoffzeugnisse}. Nur Dummy-Daten. */
@WebMvcTest(controllers = { WerkstoffzeugnisController.class, ProjektWerkstoffzeugnisController.class })
@Import({ SecurityConfig.class, ZeugnisZugriff.class, WerkstoffzeugnisSecurityTest.EchteFilterBeans.class })
class WerkstoffzeugnisSecurityTest {

    private static final String PFAD = "/api/werkstoffzeugnisse";
    private static final String TEIL = "{\"id\":1,\"seiten\":\"1\",\"bezeichnung\":\"Rohr\",\"art\":null,\"zeilenIds\":[1]}";
    private static final String ZEILE = "{\"bezeichnung\":\"Rohr\",\"werkstoff\":null,\"charge\":null,\"abmessung\":null,\"artikelnummer\":null,\"einheit\":\"Stk\",\"menge\":2.5}";
    private static final String AUFTEILUNG = "{\"version\":1,\"teile\":[" + TEIL + "]}";

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @Autowired private MockMvc mockMvc;
    @MockitoBean private ZeugnisAnsicht ansicht;
    @MockitoBean private ZeugnisAufteilen aufteilen;
    @MockitoBean private ZeugnisEntscheiden entscheiden;
    @MockitoBean private ZeugnisZeilenVonHand material;
    @MockitoBean private ZeugnisPdf pdf;
    @MockitoBean private ProjektZeugnisOrdner ordner;
    @MockitoBean private LagerZeugnisse lager;
    @MockitoBean private LieferantDokumentZugriffService zugriffService;
    @MockitoBean private AngemeldeterMitarbeiterService angemeldet;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;
    @MockitoBean private FrontendUserProfileRepository frontendUserProfileRepository;
    @TempDir private Path ordnerDerDateien;

    static Stream<MockHttpServletRequestBuilder> lesen() {
        return Stream.of(get(PFAD + "/7"), get(PFAD + "/7/pdf"), get(PFAD + "/teile/7/pdf"),
                get(PFAD + "/zeilen/7/positionen"), get(PFAD + "/projekt/7"), get(PFAD + "/projekt/7/offen"),
                get(PFAD + "/projekt/7/ohne-zeugnis"), get(PFAD + "/projekt/7/pdf"),
                get(PFAD + "/suche").param("q", "flach"));
    }

    static Stream<MockHttpServletRequestBuilder> schreiben() {
        return Stream.of(json(put(PFAD + "/7/aufteilung"), AUFTEILUNG),
                json(put(PFAD + "/zeilen/7/zuordnung"), "{\"positionIds\":[1]}"), delete(PFAD + "/zeilen/7/zuordnung"),
                json(post(PFAD + "/teile/7/zeilen"), ZEILE), json(put(PFAD + "/zeilen/7"), ZEILE),
                delete(PFAD + "/zeilen/7"),
                json(post(PFAD + "/projekt/7/teile"), "{\"teilId\":1}"), delete(PFAD + "/projekt/7/teile/1"));
    }

    static Stream<MockHttpServletRequestBuilder> alle() {
        return Stream.concat(lesen(), schreiben());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder anfrage, String inhalt) {
        return anfrage.contentType(MediaType.APPLICATION_JSON).content(inhalt);
    }

    @BeforeEach
    void maxDarfAlles() throws Exception {
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
        Mitarbeiter max = new Mitarbeiter();
        max.setId(2L);
        given(angemeldet.bearbeiter(any())).willReturn(max);
        given(angemeldet.handelnderMitarbeiter(any())).willReturn(Optional.of(max));
        given(ordner.liste(any(), any(), any())).willReturn(new ProjektZeugnisse(new Seite<>(List.of(), 0, 0, 50), 0, 0, 2,
                true));
        given(pdf.teil(any())).willReturn(datei("teil.pdf", "Zeugnis_Rohr.pdf", true));
        given(pdf.dokument(any(), any())).willReturn(datei("original.pdf", "original.pdf", false));
        given(pdf.projekt(any())).willReturn(datei("projekt.pdf", "Zeugnisse_1.pdf", true));
    }

    private ZeugnisPdf.Datei datei(String datei, String name, boolean temporaer) throws Exception {
        Path pfad = ordnerDerDateien.resolve(datei);
        Files.writeString(pfad, "inhalt");
        return new ZeugnisPdf.Datei(pfad, name, temporaer);
    }

    private void nichtsGeschehen() {
        verifyNoInteractions(ansicht, aufteilen, entscheiden, material, ordner, lager);
    }

    @ParameterizedTest
    @MethodSource("alle")
    @DisplayName("Ohne Anmeldung: 401")
    void ohneAnmeldung(MockHttpServletRequestBuilder anfrage) throws Exception {
        mockMvc.perform(anfrage.with(csrf())).andExpect(status().isUnauthorized());
        nichtsGeschehen();
    }

    @ParameterizedTest
    @MethodSource("schreiben")
    @WithMockUser
    @DisplayName("Ohne CSRF-Token: 403")
    void ohneCsrf(MockHttpServletRequestBuilder anfrage) throws Exception {
        mockMvc.perform(anfrage).andExpect(status().isForbidden());
        nichtsGeschehen();
    }

    @ParameterizedTest
    @MethodSource("alle")
    @WithMockUser
    @DisplayName("Ohne das Recht auf Werkstoffzeugnisse: 403, auch wenn Rechnungen erlaubt sind")
    void ohneRecht(MockHttpServletRequestBuilder anfrage) throws Exception {
        given(zugriffService.sichtbareTypen(any(), any())).willReturn(Optional.of(Set.of(LieferantDokumentTyp.RECHNUNG)));
        mockMvc.perform(anfrage.with(csrf())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isNotEmpty());
        nichtsGeschehen();
    }

    @ParameterizedTest
    @MethodSource("schreiben")
    @WithMockUser
    @DisplayName("Schreiben nur mit zugeordnetem Mitarbeiter")
    void ohneMitarbeiter(MockHttpServletRequestBuilder anfrage) throws Exception {
        given(angemeldet.bearbeiter(any())).willThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "kein Mitarbeiter"));
        mockMvc.perform(anfrage.with(csrf())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("kein Mitarbeiter"));
        nichtsGeschehen();
    }

    @ParameterizedTest
    @ValueSource(strings = { "/abc", "/teile/1%20OR%201=1/pdf", "/projekt/1'--", "/zeilen/x/positionen", "/-1", "/0/pdf",
            "/projekt/-5", "/teile/0/pdf" })
    @WithMockUser
    @DisplayName("Ungültige IDs: 400")
    void ungueltigeId(String pfad) throws Exception {
        mockMvc.perform(get(java.net.URI.create(PFAD + pfad.replace("'", "%27")))).andExpect(status().isBadRequest());
        nichtsGeschehen();
    }

    @Test
    @WithMockUser
    @DisplayName("Gleichzeitig gesperrt: 409 mit Satz")
    void gesperrt() throws Exception {
        org.mockito.Mockito.doThrow(new org.springframework.dao.CannotAcquireLockException("Sperre"))
                .when(aufteilen).speichere(any(), any(), any());
        mockMvc.perform(json(put(PFAD + "/7/aufteilung"), AUFTEILUNG).with(csrf())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("gerade bearbeitet")));
    }

    static Stream<MockHttpServletRequestBuilder> ungueltigeEingaben() {
        String zuViele = "[" + "1,".repeat(50) + "1]";
        Stream<MockHttpServletRequestBuilder> zeilen = Stream.of("{}", ZEILE.replace("Rohr", "  "),
                ZEILE.replace("Rohr", "x".repeat(501)), ZEILE.replace("Stk", "x".repeat(21)),
                ZEILE.replace("\"werkstoff\":null", "\"werkstoff\":\"" + "x".repeat(101) + "\""),
                ZEILE.replace("\"charge\":null", "\"charge\":\"" + "x".repeat(101) + "\""),
                ZEILE.replace("\"abmessung\":null", "\"abmessung\":\"" + "x".repeat(101) + "\""),
                ZEILE.replace("\"artikelnummer\":null", "\"artikelnummer\":\"" + "x".repeat(65) + "\""),
                ZEILE.replace("2.5", "0"), ZEILE.replace("2.5", "-1"), ZEILE.replace("2.5", "1.2345"),
                ZEILE.replace("2.5", "1234567890123"), ZEILE.replace("2.5", "\"' OR 1=1\""))
                .flatMap(z -> Stream.of(json(post(PFAD + "/teile/7/zeilen"), z), json(put(PFAD + "/zeilen/7"), z)));
        return Stream.concat(zeilen, Stream.of(json(put(PFAD + "/7/aufteilung"), "{\"version\":1,\"teile\":[]}"),
                json(post(PFAD + "/teile/0/zeilen"), ZEILE), json(put(PFAD + "/zeilen/-1"), ZEILE),
                json(post(PFAD + "/teile/abc/zeilen"), ZEILE), delete(PFAD + "/zeilen/0"),
                json(put(PFAD + "/7/aufteilung"), "{\"teile\":[" + TEIL + "]}"),
                json(put(PFAD + "/7/aufteilung"), "{\"version\":1,\"teile\":[" + (TEIL + ",").repeat(60) + TEIL + "]}"),
                json(put(PFAD + "/7/aufteilung"), AUFTEILUNG.replace("Rohr", "x".repeat(501))),
                json(put(PFAD + "/7/aufteilung"), AUFTEILUNG.replace("\"art\":null", "\"art\":\"" + "x".repeat(21) + "\"")),
                json(put(PFAD + "/zeilen/7/zuordnung"), "{\"positionIds\":" + zuViele + "}"),
                json(put(PFAD + "/zeilen/7/zuordnung"), "{\"positionIds\":[-1]}"),
                json(put(PFAD + "/zeilen/7/zuordnung"), "{}"), json(put(PFAD + "/zeilen/7/zuordnung"), "kein json"),
                json(post(PFAD + "/projekt/7/teile"), "{\"teilId\":null}")));
    }

    @ParameterizedTest
    @MethodSource("ungueltigeEingaben")
    @WithMockUser
    void ungueltigeEingabe(MockHttpServletRequestBuilder anfrage) throws Exception {
        mockMvc.perform(anfrage.with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        nichtsGeschehen();
    }

    @Test
    @WithMockUser
    @DisplayName("Riesige und negative Seiten werden begrenzt")
    void seitenGrenzen() throws Exception {
        mockMvc.perform(get(PFAD + "/projekt/7").param("seite", "-1").param("groesse", "100000"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.zeugnisse.eintraege").isArray())
                .andExpect(jsonPath("$.rechnungenNeuAufteilen").value(2));
        ArgumentCaptor<Pageable> seite = ArgumentCaptor.forClass(Pageable.class);
        verify(ordner).liste(eq(7L), seite.capture(), any());
        assertThat(seite.getValue().getPageSize()).isEqualTo(100);
        assertThat(seite.getValue().getPageNumber()).isZero();
    }

    @Test
    @WithMockUser
    @DisplayName("Skripte und SQL in der Suche gehen unverändert als Text weiter und kommen nicht zurück")
    void sucheMitSkript() throws Exception {
        String boese = "<script>alert(1)</script>' OR '1'='1";
        given(lager.suche(any(), any(), any(), any()))
                .willThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte gib mindestens 2 Zeichen ein."));
        String antwort = mockMvc.perform(get(PFAD + "/suche").param("q", boese)).andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertThat(antwort).doesNotContain("<script>");
        verify(lager).suche(eq(boese), any(), any(), any());
        mockMvc.perform(get(PFAD + "/suche")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    @DisplayName("PDF inline; Geschnittenes ist danach gelöscht, das Original nicht")
    void pdfAuslieferung() throws Exception {
        mockMvc.perform(get(PFAD + "/teile/7/pdf")).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().string("inhalt"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.startsWith("inline")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("private")));
        assertThat(ordnerDerDateien.resolve("teil.pdf")).doesNotExist();
        mockMvc.perform(get(PFAD + "/7/pdf").param("projektId", "3")).andExpect(status().isOk());
        verify(pdf).dokument(7L, 3L);
        assertThat(ordnerDerDateien.resolve("original.pdf")).exists();
    }

    @Test
    @WithMockUser
    @DisplayName("Eine SVG-Datei wird nie im Browser angezeigt")
    void unsichereDateiNurAlsDownload() throws Exception {
        given(pdf.dokument(anyLong(), any())).willReturn(datei("bild.svg", "bild.svg", false));
        mockMvc.perform(get(PFAD + "/7/pdf")).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.startsWith("attachment")));
    }

    @Test
    @WithMockUser
    void schreibenAntwortetWieVereinbart() throws Exception {
        mockMvc.perform(json(post(PFAD + "/projekt/7/teile"), "{\"teilId\":1}").with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(PFAD + "/projekt/7/teile/1").with(csrf())).andExpect(status().isNoContent());
        mockMvc.perform(json(put(PFAD + "/7/aufteilung"), AUFTEILUNG).with(csrf())).andExpect(status().isOk());
        verify(ansicht).zeugnis(eq(7L), any());
        mockMvc.perform(delete(PFAD + "/zeilen/7/zuordnung").with(csrf())).andExpect(status().isOk());
        verify(ansicht).zeile(eq(7L), any());
    }

    @Test
    @WithMockUser
    @DisplayName("Material von Hand: 201, 200, 204; Skripte bleiben Text")
    void materialVonHand() throws Exception {
        String skript = "<script>alert(1)</script>";
        given(material.trageEin(eq(7L), any(), any())).willReturn(11L);
        mockMvc.perform(json(post(PFAD + "/teile/7/zeilen"), ZEILE.replace("Rohr", skript)).with(csrf()))
                .andExpect(status().isCreated());
        verify(ansicht).zeile(eq(11L), any());
        ArgumentCaptor<ZeileEingabe> eingabe = ArgumentCaptor.forClass(ZeileEingabe.class);
        verify(material).trageEin(eq(7L), eingabe.capture(), any());
        assertThat(eingabe.getValue().bezeichnung()).isEqualTo(skript);
        mockMvc.perform(json(put(PFAD + "/zeilen/7"), ZEILE).with(csrf())).andExpect(status().isOk());
        verify(ansicht).zeile(eq(7L), any());
        mockMvc.perform(delete(PFAD + "/zeilen/7").with(csrf())).andExpect(status().isNoContent());
        verify(material).loesche(eq(7L), any());
    }
}
