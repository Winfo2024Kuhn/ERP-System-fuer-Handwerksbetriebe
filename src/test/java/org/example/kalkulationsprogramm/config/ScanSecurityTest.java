package org.example.kalkulationsprogramm.config;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.example.kalkulationsprogramm.controller.ScanController;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.ScanDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.KassenbuchGesperrtException;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.scan.ScanAbfrage;
import org.example.kalkulationsprogramm.service.scan.ScanBearbeitung;
import org.example.kalkulationsprogramm.service.scan.ScanStand;
import org.example.kalkulationsprogramm.service.scan.ScanUpload;
import org.example.kalkulationsprogramm.service.scan.ScanVorschau;
import org.example.kalkulationsprogramm.service.vorschau.UmrechnungAusgelastetException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

/** {@code /api/scans} durch die echte Filterkette: Anmeldung, Vertrag der Antworten und Fehler. */
@WebMvcTest(controllers = ScanController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({SecurityConfig.class, ScanSecurityTest.FilterBeans.class})
class ScanSecurityTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final String WAHL = "{\"art\":\"LIEFERSCHEIN\",\"lieferantId\":null,\"aufteilung\":\"VOLLSTAENDIG\",\"version\":4}";

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private AnmeldeCodes anmeldeCodes;
    @MockitoBean private ScanAbfrage abfrage;
    @MockitoBean private ScanUpload upload;
    @MockitoBean private ScanBearbeitung bearbeitung;
    @MockitoBean private ScanVorschau vorschau;

    @TestConfiguration
    static class FilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    @BeforeEach
    void vorbereiten() {
        Mitarbeiter max = new Mitarbeiter();
        max.setId(7L);
        max.setAktiv(true);
        when(anmeldeCodes.findeAktiven(TOKEN)).thenReturn(Optional.of(max));
    }

    static Stream<AbstractMockHttpServletRequestBuilder<?>> alle() {
        return Stream.of(get("/api/scans/rechte"), get("/api/scans"), get("/api/scans/40"),
                get("/api/scans/40/vorschau"), post("/api/scans/40/gesehen"),
                put("/api/scans/40").contentType(MediaType.APPLICATION_JSON).content(WAHL),
                multipart("/api/scans").file(foto()));
    }

    @ParameterizedTest
    @MethodSource("alle")
    void ohneAnmeldung401(AbstractMockHttpServletRequestBuilder<?> anfrage) throws Exception {
        mvc.perform(anfrage).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(abfrage, upload, bearbeitung, vorschau);
    }

    /** Am PC gibt es keine „eigenen Scans“; die Sitzung zählt hier nicht als Handy. */
    @ParameterizedTest
    @MethodSource("alle")
    @WithMockUser(roles = "ADMIN")
    void sitzungVomPc403(AbstractMockHttpServletRequestBuilder<?> anfrage) throws Exception {
        mvc.perform(anfrage.with(csrf())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Nur in der Handy-App verfügbar."));
        verifyNoInteractions(abfrage, upload, bearbeitung, vorschau);
    }

    @Test
    @WithMockUser
    void sitzungOhneCsrf403() throws Exception {
        mvc.perform(post("/api/scans/40/gesehen")).andExpect(status().isForbidden());
        verifyNoInteractions(bearbeitung);
    }

    @Test
    void scanHatDieFelderDesVertrags() throws Exception {
        when(abfrage.scan(7L, 40L)).thenReturn(scan());
        mvc.perform(mitCode(get("/api/scans/40"))).andExpect(status().isOk()).andExpect(content().json("""
                {"id":40,"stand":"LIEFERANT_OFFEN","uploadDatum":"2026-09-01T08:15:00","art":"LIEFERSCHEIN",
                 "artName":"Lieferschein","nummer":"LS-1","datum":"2026-09-01","lieferantId":null,"lieferantName":null,
                 "gelesenerLieferant":"Stahlhandel","lieferantVorschlaege":[{"id":3,"name":"Stahlhandel Muster"}],
                 "betragBrutto":119.00,"aufteilung":"VOLLSTAENDIG","meldung":null,"aenderbar":true,"hatVorschau":true,
                 "nachtraeglichErlaubt":false,"positionenGelesen":false,"lieferungId":31,"version":4}
                """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void rechteUndListe() throws Exception {
        when(abfrage.rechte(7L)).thenReturn(new ScanDto.Rechte(true,
                List.of(new ScanDto.Art(LieferantDokumentTyp.BELEG, "Kassenbon oder Beleg")), true, 2));
        when(abfrage.liste(7L, 0, 25)).thenReturn(new ScanDto.Liste(List.of(scan()), true));

        mvc.perform(mitCode(get("/api/scans/rechte"))).andExpect(status().isOk()).andExpect(content().json("""
                {"darfScannen":true,"arten":[{"typ":"BELEG","name":"Kassenbon oder Beleg"}],"darfAufteilen":true,
                 "nichtAngenommen":2}""", org.springframework.test.json.JsonCompareMode.STRICT));
        mvc.perform(mitCode(get("/api/scans"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.eintraege[0].id").value(40)).andExpect(jsonPath("$.hatMehr").value(true));
    }

    @Test
    void hochladenOhneTokenParameter() throws Exception {
        when(upload.hochladen(eq(7L), any(), eq(3L), eq("LIEFERSCHEIN"))).thenReturn(scan());
        mvc.perform(mitCode(multipart("/api/scans").file(foto()).param("lieferantId", "3").param("art", "LIEFERSCHEIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(40));
    }

    @Test
    void ungueltigeDateiUndFehlendeDatei400() throws Exception {
        doThrow(new IllegalArgumentException("Dateityp nicht erlaubt.")).when(upload).hochladen(anyLong(), any(), any(), any());
        doThrow(new IllegalArgumentException("Datei fehlt")).when(upload).hochladen(anyLong(), isNull(), any(), any());
        mvc.perform(mitCode(multipart("/api/scans").file(foto()))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Dateityp nicht erlaubt."));
        mvc.perform(mitCode(multipart("/api/scans"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Datei fehlt"));
    }

    @Test
    void unlesbareAngaben400OhneInnereien() throws Exception {
        for (String json : List.of("{\"art\":\"LIEFERSCHEIN\",\"lieferantId\":\"1 OR 1=1\",\"aufteilung\":\"VOLLSTAENDIG\"}",
                "{\"lieferantId\":{}}")) {
            mvc.perform(mitCode(put("/api/scans/40")).contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty())
                    .andExpect(content().string(not(containsString("Exception"))));
        }
        mvc.perform(mitCode(multipart("/api/scans").file(foto()).param("lieferantId", "'; DROP TABLE beleg; --")))
                .andExpect(status().isBadRequest()).andExpect(content().string(not(containsString("DROP"))));
        mvc.perform(mitCode(get("/api/scans/99999999999999999999"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(bearbeitung, upload);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/scans/abc", "/api/scans/-1", "/api/scans/40/datei", "/api/scans/40/vorschau/x"})
    void andereAdressenBleibenZu(String adresse) throws Exception {
        mvc.perform(mitCode(get(adresse))).andExpect(status().isForbidden());
        verifyNoInteractions(abfrage, vorschau);
    }

    @Test
    void fehlerDerDiensteKommenMitMeldungAn() throws Exception {
        String text = "<script>alert(1)</script>";
        pruefeFehler(new ResponseStatusException(HttpStatus.NOT_FOUND, "Diesen Scan gibt es nicht mehr."), 404);
        pruefeFehler(new ResponseStatusException(HttpStatus.FORBIDDEN, "Rechnungen darfst du nicht scannen."), 403);
        pruefeFehler(new ResponseStatusException(HttpStatus.CONFLICT, "Nicht mehr änderbar."), 409);
        pruefeFehler(new KassenbuchGesperrtException("Der Monat ist abgeschlossen.", null), 409);
        pruefeFehler(new CannotAcquireLockException("intern"), 409);
        pruefeFehler(new UngueltigeEingabeException("Bitte wähle eine Art."), 400);
        mvc.perform(mitCode(put("/api/scans/40")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"art\":\"" + text + "\"}")).andExpect(content().contentTypeCompatibleWith("application/json"));
    }

    @Test
    void gesehen204() throws Exception {
        mvc.perform(mitCode(post("/api/scans/40/gesehen"))).andExpect(status().isNoContent());
        verify(bearbeitung).gesehen(7L, 40L);
    }

    /** Die mobile Filterkette setzt „no-store“; die Vorschau darf das Handy behalten, muss aber nachfragen. */
    @Test
    void vorschauWirdPrivatBehaltenUndNachgefragt() throws Exception {
        when(vorschau.vorschau(7L, 40L, null)).thenReturn(new ScanVorschau.Bild("\"v1\"", new byte[]{1, 2}));
        when(vorschau.vorschau(7L, 40L, "\"v1\"")).thenReturn(new ScanVorschau.Bild("\"v1\"", null));

        mvc.perform(mitCode(get("/api/scans/40/vorschau"))).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG)).andExpect(header().string("ETag", "\"v1\""))
                .andExpect(header().stringValues("Cache-Control", "no-cache, private"))
                .andExpect(header().stringValues("X-Content-Type-Options", "nosniff"));
        mvc.perform(mitCode(get("/api/scans/40/vorschau")).header("If-None-Match", "\"v1\""))
                .andExpect(status().isNotModified());
    }

    @Test
    void vorschauAusgelastet503() throws Exception {
        when(vorschau.vorschau(anyLong(), anyLong(), any())).thenThrow(new UmrechnungAusgelastetException());
        mvc.perform(mitCode(get("/api/scans/40/vorschau"))).andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "5"));
    }

    private void pruefeFehler(RuntimeException fehler, int status) throws Exception {
        doThrow(fehler).when(bearbeitung).aendern(anyLong(), anyLong(), any());
        mvc.perform(mitCode(put("/api/scans/40")).contentType(MediaType.APPLICATION_JSON).content(WAHL))
                .andExpect(status().is(status)).andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(content().string(not(containsString("intern"))));
    }

    private static <T extends AbstractMockHttpServletRequestBuilder<T>> T mitCode(T anfrage) {
        return anfrage.header("X-Auth-Token", TOKEN);
    }

    private static MockMultipartFile foto() {
        return new MockMultipartFile("datei", "scan.jpg", "image/jpeg", new byte[]{1, 2, 3});
    }

    private static ScanDto.Scan scan() {
        return new ScanDto.Scan(40L, ScanStand.LIEFERANT_OFFEN, LocalDateTime.of(2026, 9, 1, 8, 15, 0, 123_000_000),
                LieferantDokumentTyp.LIEFERSCHEIN, "Lieferschein", "LS-1", LocalDate.of(2026, 9, 1), null, null,
                "Stahlhandel", List.of(new ScanDto.Lieferant(3L, "Stahlhandel Muster")), new BigDecimal("119.00"),
                BelegAufteilungsModus.VOLLSTAENDIG, null, true, true, false, false, 31L, 4L);
    }
}
