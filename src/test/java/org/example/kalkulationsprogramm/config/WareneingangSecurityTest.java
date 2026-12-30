package org.example.kalkulationsprogramm.config;

import static org.hamcrest.Matchers.blankString;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.example.kalkulationsprogramm.controller.WareneingangController;
import org.example.kalkulationsprogramm.controller.WareneingangEinstellungController;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.WareneingangErgebnis;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangDto;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.example.kalkulationsprogramm.service.wareneingang.KontrolleErfassung;
import org.example.kalkulationsprogramm.service.wareneingang.KontrolleFotos;
import org.example.kalkulationsprogramm.service.wareneingang.LieferungAbfrage;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangEinstellung;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangKonflikt;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangKonflikt.Code;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangZugriff;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

/** {@code /api/wareneingang} und seine Einstellung durch die echte Filterkette: Anmeldung, Vertrag und Fehler. */
@WebMvcTest(controllers = {WareneingangController.class, WareneingangEinstellungController.class},
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ZeiterfassungSecurityFilter.class))
@Import({SecurityConfig.class, WareneingangSecurityTest.FilterBeans.class})
class WareneingangSecurityTest {

    private static final String TOKEN = "12345678-1234-4234-8234-123456789abc";
    private static final UUID VORGANG = UUID.fromString("22345678-1234-4234-8234-123456789abc");
    private static final String KONTROLLE = "/api/wareneingang/lieferungen/40/kontrolle";
    private static final String FOTOS = "/api/wareneingang/kontrollen/9/fotos";
    private static final String ZU_VORGANG = "/api/wareneingang/kontrollen/vorgang/" + VORGANG;
    private static final String EINSTELLUNG = "/api/einstellungen/wareneingang";
    private static final String PASST = "{\"vorgangId\":\"" + VORGANG + "\",\"stand\":\"abc\",\"positionen\":[]}";

    @Autowired private MockMvc mvc;
    @MockitoBean private FrontendUserDetailsService users;
    @MockitoBean private AnmeldeCodes anmeldeCodes;
    @MockitoBean private LieferungAbfrage abfrage;
    @MockitoBean private KontrolleErfassung erfassung;
    @MockitoBean private KontrolleFotos fotos;
    @MockitoBean private WareneingangEinstellung einstellung;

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
        return Stream.of(get("/api/wareneingang/stand"), get("/api/wareneingang/lieferungen"),
                get("/api/wareneingang/lieferungen/40"), get(ZU_VORGANG),
                post(KONTROLLE).contentType(MediaType.APPLICATION_JSON).content(PASST),
                multipart(FOTOS).file(foto()).param("fotoId", VORGANG.toString()));
    }

    // ===================== Anmeldung =====================

    @ParameterizedTest
    @MethodSource("alle")
    void ohneAnmeldung401(AbstractMockHttpServletRequestBuilder<?> anfrage) throws Exception {
        mvc.perform(anfrage).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(abfrage, erfassung, fotos);
    }

    @ParameterizedTest
    @MethodSource("alle")
    @WithMockUser(roles = "ADMIN")
    void sitzungVomPc403(AbstractMockHttpServletRequestBuilder<?> anfrage) throws Exception {
        mvc.perform(anfrage.with(csrf())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Nur in der Handy-App verfügbar."));
        verifyNoInteractions(abfrage, erfassung, fotos);
    }

    @Test
    @WithMockUser
    void sitzungOhneCsrf403() throws Exception {
        mvc.perform(post(KONTROLLE).contentType(MediaType.APPLICATION_JSON).content(PASST))
                .andExpect(status().isForbidden());
        verifyNoInteractions(erfassung);
    }

    // ===================== Vertrag =====================

    @Test
    void standUndListe() throws Exception {
        when(abfrage.stand(7L)).thenReturn(new WareneingangDto.Stand(true, true, 3));
        when(abfrage.liste(7L, "LS", 1, 25)).thenReturn(new Seite<>(List.of(lieferung()), 26, 1, 25));

        mvc.perform(mitCode(get("/api/wareneingang/stand"))).andExpect(status().isOk()).andExpect(content().json(
                "{\"erweitert\":true,\"darfKontrollieren\":true,\"offen\":3}", JsonCompareMode.STRICT));
        mvc.perform(mitCode(get("/api/wareneingang/lieferungen?suche=LS&page=1"))).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"eintraege":[{"id":40,"lieferantName":"Muster GmbH","nummer":"LS-2","datum":"2026-09-01",
                         "eingegangenAm":"2026-09-01T08:15:00","ausEmail":true}],"gesamt":26,"seite":1,"seitenGroesse":25}
                        """, JsonCompareMode.STRICT));
        mvc.perform(mitCode(get("/api/wareneingang/lieferungen?page=-1&size=100000"))).andExpect(status().isOk());
        verify(abfrage).liste(7L, null, -1, 100_000);
    }

    /** Strenger Vergleich: Ein Preisfeld fiele hier auf. */
    @Test
    void detailHatGenauDieFelderDesVertrags() throws Exception {
        when(abfrage.detail(7L, 40L)).thenReturn(new WareneingangDto.LieferungDetail(lieferung(),
                new WareneingangDto.Bestellung("AB-1", LocalDate.of(2026, 8, 1)),
                List.of(new WareneingangDto.Position("L5", "Rohr", null, null, null, null, "Stk", new BigDecimal("4"), "Stk",
                        new BigDecimal("3"), null, WareneingangHinweis.NOCH_OFFEN)), kontrolle(), "abc", true));
        mvc.perform(mitCode(get("/api/wareneingang/lieferungen/40"))).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"lieferung":{"id":40,"lieferantName":"Muster GmbH","nummer":"LS-2","datum":"2026-09-01",
                          "eingegangenAm":"2026-09-01T08:15:00","ausEmail":true},
                         "bestellung":{"nummer":"AB-1","datum":"2026-08-01"},
                         "positionen":[{"schluessel":"L5","bezeichnung":"Rohr","artikelnummer":null,"werkstoff":null,
                          "abmessung":null,"charge":null,"einheit":"Stk","bestellt":4,"bestelltEinheit":"Stk",
                          "lautLieferschein":3,"schonGeliefert":null,"hinweis":"NOCH_OFFEN"}],
                         "kontrolle":{"id":9,"am":"2026-09-02T07:00:05","von":"Max Mustermann","ergebnis":"MANGEL",
                          "reklamationId":12},
                         "stand":"abc","positionenWerdenGelesen":true}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void kontrolleUndFoto201() throws Exception {
        WareneingangDto.Eingabe eingabe = new WareneingangDto.Eingabe(VORGANG, "abc", List.of(new WareneingangDto.PositionEingabe(
                "L5", null, null, null, new BigDecimal("3"), WareneingangMangel.MENGE_FALSCH, "eins fehlt")));
        when(erfassung.speichere(7L, 40L, eingabe)).thenReturn(new WareneingangDto.KontrolleErgebnis(kontrolle(),
                List.of(new WareneingangDto.PositionId(0, 77L))));
        when(fotos.speichere(eq(7L), eq(9L), eq(VORGANG), eq(77L), any())).thenReturn(new WareneingangDto.Foto(5L));

        mvc.perform(mitCode(post(KONTROLLE)).contentType(MediaType.APPLICATION_JSON).content("""
                {"vorgangId":"%s","stand":"abc","positionen":[{"schluessel":"L5","bezeichnung":null,"einheit":null,
                 "lautLieferschein":null,"angekommen":3,"mangel":"MENGE_FALSCH","bemerkung":"eins fehlt"}]}
                """.formatted(VORGANG))).andExpect(status().isCreated()).andExpect(content().json("""
                {"kontrolle":{"id":9,"am":"2026-09-02T07:00:05","von":"Max Mustermann","ergebnis":"MANGEL",
                 "reklamationId":12},"positionen":[{"eingabeIndex":0,"id":77}]}""", JsonCompareMode.STRICT));
        mvc.perform(mitCode(multipart(FOTOS).file(foto())).param("fotoId", VORGANG.toString()).param("positionId", "77"))
                .andExpect(status().isCreated()).andExpect(content().json("{\"id\":5}", JsonCompareMode.STRICT));
    }

    @Test
    void verloreneAntwortNachfragen() throws Exception {
        when(abfrage.vorgang(7L, VORGANG)).thenReturn(new WareneingangDto.KontrolleErgebnis(kontrolle(),
                List.of(new WareneingangDto.PositionId(0, 77L))));
        mvc.perform(mitCode(get(ZU_VORGANG))).andExpect(status().isOk()).andExpect(content().json("""
                {"kontrolle":{"id":9,"am":"2026-09-02T07:00:05","von":"Max Mustermann","ergebnis":"MANGEL",
                 "reklamationId":12},"positionen":[{"eingabeIndex":0,"id":77}]}""", JsonCompareMode.STRICT));
        verifyNoInteractions(erfassung);
    }

    /**
     * Mit dem echten Dienst: Nur ein 404 mit Satz heißt für das Handy „sicher nicht gespeichert“, ohne Text bliebe der
     * Entwurf hängen.
     */
    @Test
    void nichtGespeicherterVorgangIst404MitSatz() throws Exception {
        LieferungAbfrage echt = new LieferungAbfrage(mock(WareneingangZugriff.class), einstellung, null,
                mock(WareneingangKontrolleRepository.class), null, null, null);
        when(abfrage.vorgang(7L, VORGANG)).thenAnswer(a -> echt.vorgang(7L, VORGANG));
        mvc.perform(mitCode(get(ZU_VORGANG))).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").isString()).andExpect(jsonPath("$.message").value(not(blankString())));
    }

    // ===================== Ungültige Eingaben und Fehler =====================

    @Test
    void unlesbareAngaben400OhneInnereien() throws Exception {
        for (String json : List.of("{\"vorgangId\":\"1 OR 1=1\",\"positionen\":[]}", "[]", "{kein json", "",
                "{\"vorgangId\":\"" + VORGANG + "\",\"positionen\":[{\"mangel\":\"<script>alert(1)</script>\"}]}")) {
            mvc.perform(mitCode(post(KONTROLLE)).contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty())
                    .andExpect(content().string(not(containsString("script"))))
                    .andExpect(content().string(not(containsString("Exception"))));
        }
        mvc.perform(mitCode(multipart(FOTOS).file(foto())).param("fotoId", "'; DROP TABLE wareneingang_foto; --"))
                .andExpect(status().isBadRequest()).andExpect(content().string(not(containsString("DROP"))));
        mvc.perform(mitCode(get("/api/wareneingang/lieferungen/99999999999999999999"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(mitCode(get("/api/wareneingang/lieferungen?page=abc"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(erfassung, fotos, abfrage);
    }

    /** Fehlende Teile lehnt der Dienst mit einem verständlichen Satz ab. */
    @Test
    void fehlendeFotoAngabenGehenAnDenDienst() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte schick ein Foto.")).when(fotos)
                .speichere(anyLong(), anyLong(), isNull(), isNull(), isNull());
        mvc.perform(mitCode(multipart(FOTOS))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte schick ein Foto."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/wareneingang", "/api/wareneingang/lieferungen/abc", "/api/wareneingang/lieferungen/-1",
            "/api/wareneingang/kontrollen/9/fotos", "/api/wareneingang/stand/x", "/api/wareneingang/kontrollen/vorgang/9",
            "/api/wareneingang/kontrollen/vorgang/1 OR 1=1"})
    void andereAdressenBleibenZu(String adresse) throws Exception {
        mvc.perform(mitCode(get(adresse))).andExpect(status().isForbidden());
        verifyNoInteractions(abfrage, fotos);
    }

    @Test
    void fehlerDerDiensteKommenMitMeldungAn() throws Exception {
        pruefeFehler(new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Lieferung gibt es nicht mehr."), 404);
        pruefeFehler(new ResponseStatusException(HttpStatus.FORBIDDEN, "Du darfst nicht."), 403);
        pruefeFehler(new DataIntegrityViolationException("intern"), 500);
        doThrow(new IOException("/intern/pfad")).when(fotos).speichere(any(), any(), any(), any(), any());
        mvc.perform(mitCode(multipart(FOTOS).file(foto())).param("fotoId", VORGANG.toString()))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(content().string(not(containsString("intern"))));
    }

    @ParameterizedTest
    @EnumSource(Code.class)
    void jedeAblehnung409TraegtIhrenCode(Code code) throws Exception {
        String meldung = "Die Wareneingangskontrolle ist ausgeschaltet.";
        pruefe409(new WareneingangKonflikt(code, meldung), code, meldung);
        doThrow(new WareneingangKonflikt(code, meldung)).when(abfrage).detail(7L, 40L);
        mvc.perform(mitCode(get("/api/wareneingang/lieferungen/40"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(code.name())).andExpect(jsonPath("$.message").value(meldung));
    }

    @Test
    void gesperrtHeisstGleichNochEinmalVersuchen() throws Exception {
        String meldung = "Die Lieferung wird gerade gespeichert. Bitte versuche es gleich noch einmal.";
        pruefe409(new CannotAcquireLockException("intern"), Code.WIRD_GESPEICHERT, meldung);
        pruefe409(new ObjectOptimisticLockingFailureException("intern", 40L), Code.WIRD_GESPEICHERT, meldung);
        doThrow(new CannotAcquireLockException("intern")).when(fotos).speichere(any(), any(), any(), any(), any());
        mvc.perform(mitCode(multipart(FOTOS).file(foto())).param("fotoId", VORGANG.toString()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("WIRD_GESPEICHERT"));
    }

    // ===================== Einstellung am PC =====================

    @Test
    void einstellungOhneAnmeldung401() throws Exception {
        mvc.perform(get(EINSTELLUNG)).andExpect(status().isUnauthorized());
        verifyNoInteractions(einstellung);
    }

    @Test
    @WithMockUser(roles = "USER")
    void lesenDarfJederAngemeldeteSchreibenNicht() throws Exception {
        when(einstellung.istErweitert()).thenReturn(true);
        mvc.perform(get(EINSTELLUNG)).andExpect(status().isOk())
                .andExpect(content().json("{\"erweitert\":true}", JsonCompareMode.STRICT));
        mvc.perform(einstellen("{\"erweitert\":false}").with(csrf())).andExpect(status().isForbidden());
        verify(einstellung, org.mockito.Mockito.never()).speichere(any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminSchaltetUm() throws Exception {
        when(einstellung.speichere(true)).thenReturn(true);
        when(einstellung.speichere(null)).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte angeben."));
        mvc.perform(einstellen("{\"erweitert\":true}")).andExpect(status().isForbidden());
        mvc.perform(einstellen("{\"erweitert\":true}").with(csrf())).andExpect(status().isOk())
                .andExpect(content().json("{\"erweitert\":true}", JsonCompareMode.STRICT));
        for (String json : List.of("{}", "{\"erweitert\":\"<script>\"}", "", "null")) {
            mvc.perform(einstellen(json).with(csrf())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
    }

    @Test
    void handyKommtNichtAnDieEinstellung() throws Exception {
        mvc.perform(mitCode(get(EINSTELLUNG))).andExpect(status().is4xxClientError());
        verifyNoInteractions(einstellung);
    }

    private void pruefe409(RuntimeException fehler, Code code, String meldung) throws Exception {
        doThrow(fehler).when(erfassung).speichere(anyLong(), anyLong(), any());
        mvc.perform(mitCode(post(KONTROLLE)).contentType(MediaType.APPLICATION_JSON).content(PASST))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(code.name()))
                .andExpect(jsonPath("$.message").value(meldung))
                .andExpect(content().string(not(containsString("intern"))));
    }

    private void pruefeFehler(RuntimeException fehler, int status) throws Exception {
        doThrow(fehler).when(erfassung).speichere(anyLong(), anyLong(), any());
        mvc.perform(mitCode(post(KONTROLLE)).contentType(MediaType.APPLICATION_JSON).content(PASST))
                .andExpect(status().is(status)).andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(content().string(not(containsString("intern"))));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder einstellen(String json) {
        return put(EINSTELLUNG).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static <T extends AbstractMockHttpServletRequestBuilder<T>> T mitCode(T anfrage) {
        return anfrage.header("X-Auth-Token", TOKEN);
    }

    private static MockMultipartFile foto() {
        return new MockMultipartFile("datei", "foto.jpg", "image/jpeg", new byte[]{1, 2, 3});
    }

    private static WareneingangDto.Lieferung lieferung() {
        return new WareneingangDto.Lieferung(40L, "Muster GmbH", "LS-2", LocalDate.of(2026, 9, 1),
                LocalDateTime.of(2026, 9, 1, 8, 15, 0, 123_000_000), true);
    }

    private static WareneingangDto.Kontrolle kontrolle() {
        return new WareneingangDto.Kontrolle(9L, LocalDateTime.of(2026, 9, 2, 7, 0, 5), "Max Mustermann",
                WareneingangErgebnis.MANGEL, 12L);
    }
}
