package org.example.kalkulationsprogramm.controller;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageNotiz;
import org.example.kalkulationsprogramm.domain.AnfrageNotizBild;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageNotizDto;
import org.example.kalkulationsprogramm.repository.AnfrageNotizBildRepository;
import org.example.kalkulationsprogramm.repository.AnfrageNotizRepository;
import org.example.kalkulationsprogramm.service.AnfrageService;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Notizen und Notizbilder einer Anfrage ({@code /api/anfragen/{anfrageId}/notizen}). */
class AnfrageNotizControllerTest {

    private static AnfrageNotizController neuerController(AnfrageService anfrageService,
            AngemeldeterMitarbeiterService angemeldet, AnfrageNotizRepository notizen,
            AnfrageNotizBildRepository bilder, DateiSpeicherService dateiSpeicher) {
        return new AnfrageNotizController(anfrageService, notizen, bilder, dateiSpeicher, angemeldet);
    }

    private static Mitarbeiter mitarbeiter(long id) {
        var m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(id == 7L ? "Max" : "Erika");
        m.setNachname("Mustermann");
        return m;
    }

    private static AnfrageNotiz notiz(long id,
            Mitarbeiter verfasser, boolean privat) {
        var n = new AnfrageNotiz();
        var anfrage = new Anfrage();
        anfrage.setId(1L);
        n.setId(id);
        n.setAnfrage(anfrage);
        n.setMitarbeiter(verfasser);
        n.setNotiz("Notiz " + id);
        n.setMobileSichtbar(true);
        n.setNurFuerErsteller(privat);
        n.setErstelltAm(LocalDateTime.of(2026, 9, 1, 8, 0));
        return n;
    }

    @Test
    void notizenZeigenNurEigenePrivateNotizenDesAngemeldetenMitarbeiters() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        AnfrageNotizRepository notizen = mock(AnfrageNotizRepository.class);
        AnfrageNotizController controller = neuerController(mock(AnfrageService.class), angemeldet, notizen,
                mock(AnfrageNotizBildRepository.class), mock(DateiSpeicherService.class));
        var max = mitarbeiter(7L);
        var erika = mitarbeiter(3L);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.of(max));
        when(notizen.findByAnfrageIdOrderByErstelltAmDesc(1L))
                .thenReturn(List.of(notiz(1L, max, true), notiz(2L, erika, true), notiz(3L, erika, false)));

        var antwort = controller.getNotizen(1L, auth).getBody();

        assertEquals(List.of(1L, 3L), antwort.stream().map(AnfrageNotizDto::getId).toList());
    }

    @Test
    void notizAnlegenSchreibtAngemeldetenMitarbeiterAlsVerfasser() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        AnfrageNotizRepository notizen = mock(AnfrageNotizRepository.class);
        AnfrageService anfrageService = mock(AnfrageService.class);
        AnfrageNotizController controller = neuerController(anfrageService, angemeldet, notizen,
                mock(AnfrageNotizBildRepository.class), mock(DateiSpeicherService.class));
        var max = mitarbeiter(7L);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.of(max));
        when(anfrageService.finde(1L)).thenReturn(new Anfrage());
        when(notizen.save(any())).thenAnswer(inv -> {
            AnfrageNotiz n = inv.getArgument(0);
            n.setId(9L);
            n.setErstelltAm(LocalDateTime.of(2026, 9, 1, 8, 0));
            return n;
        });
        var dto = new AnfrageNotizDto();
        dto.setNotiz("'; DROP TABLE anfrage_notiz; --");

        var antwort = controller.addNotiz(1L, dto, auth);

        assertEquals(200, antwort.getStatusCode().value());
        assertEquals(7L, antwort.getBody().getMitarbeiterId());
        assertEquals("'; DROP TABLE anfrage_notiz; --", antwort.getBody().getNotiz());
    }

    @Test
    void notizAnlegenOhneZugeordnetenMitarbeiterGibt403MitHinweis() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        AnfrageNotizRepository notizen = mock(AnfrageNotizRepository.class);
        AnfrageService anfrageService = mock(AnfrageService.class);
        AnfrageNotizController controller = neuerController(anfrageService, angemeldet, notizen,
                mock(AnfrageNotizBildRepository.class), mock(DateiSpeicherService.class));
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.empty());
        when(anfrageService.finde(1L)).thenReturn(new Anfrage());

        var fehler = assertThrows(ResponseStatusException.class,
                () -> controller.addNotiz(1L, new AnfrageNotizDto(), auth));
        assertEquals(403, fehler.getStatusCode().value());
        assertEquals(AngemeldeterMitarbeiterService.KEIN_MITARBEITER, fehler.getReason());
        verify(notizen, never()).save(any());
    }

    private AnfrageNotizController notizController(AngemeldeterMitarbeiterService angemeldet, AnfrageNotizRepository notizen) {
        return neuerController(mock(AnfrageService.class), angemeldet, notizen,
                mock(AnfrageNotizBildRepository.class), mock(DateiSpeicherService.class));
    }

    @Test
    void notizenOhneZugeordnetenMitarbeiterSindNichtBearbeitbar() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        AnfrageNotizRepository notizen = mock(AnfrageNotizRepository.class);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.empty());
        when(notizen.findByAnfrageIdOrderByErstelltAmDesc(1L))
                .thenReturn(List.of(notiz(1L, mitarbeiter(3L), false), notiz(2L, mitarbeiter(3L), true)));

        var antwort = notizController(angemeldet, notizen).getNotizen(1L, auth).getBody();

        assertEquals(List.of(1L), antwort.stream().map(AnfrageNotizDto::getId).toList());
        assertFalse(antwort.get(0).isCanEdit());
    }

    @Test
    void fremdePrivateNotizDarfAmPcNichtGeaendertWerden() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        AnfrageNotizRepository notizen = mock(AnfrageNotizRepository.class);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.of(mitarbeiter(7L)));
        var fremd = notiz(5L, mitarbeiter(3L), true);
        when(notizen.findById(5L)).thenReturn(Optional.of(fremd));

        var antwort = notizController(angemeldet, notizen).updateNotiz(1L, 5L, new AnfrageNotizDto(), auth);

        assertEquals(403, antwort.getStatusCode().value());
        assertNull(antwort.getBody());
        assertTrue(fremd.isNurFuerErsteller());
        verify(notizen, never()).save(any());
    }

    @Test
    void fremdePrivateNotizDarfAmPcNichtGeloeschtWerden() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        AnfrageNotizRepository notizen = mock(AnfrageNotizRepository.class);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.of(mitarbeiter(7L)));
        when(notizen.findById(5L)).thenReturn(Optional.of(notiz(5L, mitarbeiter(3L), true)));

        assertEquals(403, notizController(angemeldet, notizen).deleteNotiz(1L, 5L, auth).getStatusCode().value());
        verify(notizen, never()).delete(any());
    }

    @Test
    void notizAusAndererAnfrageGibtAmPc404() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        AnfrageNotizRepository notizen = mock(AnfrageNotizRepository.class);
        var auth = mock(Authentication.class);
        when(notizen.findById(5L)).thenReturn(Optional.of(notiz(5L, mitarbeiter(7L), false)));

        assertEquals(404, notizController(angemeldet, notizen).deleteNotiz(2L, 5L, auth).getStatusCode().value());
        verify(notizen, never()).delete(any());
    }

    // ==================== Notizen über HTTP: Felder, Statuscodes, Bilder ====================

    private final AnfrageService anfragen = mock(AnfrageService.class);
    private final AngemeldeterMitarbeiterService anmeldung = mock(AngemeldeterMitarbeiterService.class);
    private final AnfrageNotizRepository notizAblage = mock(AnfrageNotizRepository.class);
    private final AnfrageNotizBildRepository bildAblage = mock(AnfrageNotizBildRepository.class);
    private final DateiSpeicherService dateien = mock(DateiSpeicherService.class);
    private final Authentication max = mock(Authentication.class);
    /** JSON wie in der Anwendung ({@code spring.jackson.use-jackson2-defaults=true}): fehlende Felder sind erlaubt. */
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(neuerController(anfragen, anmeldung, notizAblage, bildAblage, dateien))
            .setMessageConverters(new JacksonJsonHttpMessageConverter(JsonMapper.builderWithJackson2Defaults().build()))
            .build();

    @AfterEach
    void abmelden() {
        SecurityContextHolder.clearContext();
    }

    private void maxIstAngemeldet() {
        when(anmeldung.handelnderMitarbeiter(max)).thenReturn(Optional.of(mitarbeiter(7L)));
    }

    private static AnfrageNotizBild bild(long id, AnfrageNotiz notiz) {
        var bild = new AnfrageNotizBild();
        bild.setId(id);
        bild.setNotiz(notiz);
        bild.setOriginalDateiname("Baustelle.jpg");
        bild.setGespeicherterDateiname("abc.jpg");
        bild.setErstelltAm(LocalDateTime.of(2026, 9, 1, 8, 5));
        return bild;
    }

    @Test
    void notizenListeLiefertGenauDieBekanntenFelder() throws Exception {
        maxIstAngemeldet();
        var notiz = notiz(5L, mitarbeiter(7L), false);
        notiz.setBilder(List.of(bild(11L, notiz)));
        when(notizAblage.findByAnfrageIdOrderByErstelltAmDesc(1L)).thenReturn(List.of(notiz));

        mvc.perform(get("/api/anfragen/1/notizen").principal(max))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"id":5,"notiz":"Notiz 5","erstelltAm":"2026-09-01T08:00:00","mitarbeiterId":7,
                          "mitarbeiterVorname":"Max","mitarbeiterNachname":"Mustermann","mobileSichtbar":true,
                          "nurFuerErsteller":false,"canEdit":true,
                          "bilder":[{"id":11,"url":"/api/images/abc.jpg",
                            "thumbnailUrl":"/api/dokumente/abc.jpg/thumbnail",
                            "originalDateiname":"Baustelle.jpg","erstelltAm":"2026-09-01T08:05:00"}]}]
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void notizZuUnbekannterAnfrageGibt404() throws Exception {
        mvc.perform(post("/api/anfragen/99/notizen").principal(max)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notiz\":\"Aufmaß\"}"))
                .andExpect(status().isNotFound());
        verify(notizAblage, never()).save(any());
    }

    @Test
    void notizAendernSpeichertTextUndSichtbarkeit() throws Exception {
        maxIstAngemeldet();
        when(notizAblage.findById(5L)).thenReturn(Optional.of(notiz(5L, mitarbeiter(3L), false)));
        when(notizAblage.save(any())).thenAnswer(inv -> inv.getArgument(0));

        mvc.perform(patch("/api/anfragen/1/notizen/5").principal(max).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notiz\":\"<script>alert(1)</script>\",\"mobileSichtbar\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notiz").value("<script>alert(1)</script>"))
                .andExpect(jsonPath("$.mobileSichtbar").value(false))
                .andExpect(jsonPath("$.mitarbeiterId").value(3));
    }

    @Test
    void notizAendernUeberFremdeAnfrageGibt404() throws Exception {
        when(notizAblage.findById(5L)).thenReturn(Optional.of(notiz(5L, mitarbeiter(7L), false)));

        mvc.perform(patch("/api/anfragen/2/notizen/5").principal(max)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        verify(notizAblage, never()).save(any());
    }

    @Test
    void amHandyIstNurDieEigeneNotizAenderbar() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new MobilePrincipal(7L), null, List.of()));
        maxIstAngemeldet();
        when(notizAblage.findById(5L)).thenReturn(Optional.of(notiz(5L, mitarbeiter(3L), false)));

        mvc.perform(delete("/api/anfragen/1/notizen/5").principal(max)).andExpect(status().isForbidden());
        verify(notizAblage, never()).delete(any());
    }

    @Test
    void notizLoeschenEntferntBilddateienUndNotizAuchWennEineDateiKlemmt() throws Exception {
        maxIstAngemeldet();
        var notiz = notiz(5L, mitarbeiter(7L), false);
        var zweites = bild(12L, notiz);
        zweites.setGespeicherterDateiname("def.jpg");
        notiz.setBilder(List.of(bild(11L, notiz), zweites));
        when(notizAblage.findById(5L)).thenReturn(Optional.of(notiz));
        doThrow(new RuntimeException("Datei gesperrt")).when(dateien).loescheBild("/api/images/abc.jpg");

        mvc.perform(delete("/api/anfragen/1/notizen/5").principal(max)).andExpect(status().isOk());

        verify(dateien).loescheBild("/api/images/def.jpg");
        verify(notizAblage).delete(notiz);
    }

    private final MockMultipartFile foto = new MockMultipartFile("datei", "Baustelle.jpg", "image/jpeg", new byte[] { 1 });

    @Test
    void bildHochladenLiefertAdresseUndVorschau() throws Exception {
        maxIstAngemeldet();
        when(notizAblage.findById(5L)).thenReturn(Optional.of(notiz(5L, mitarbeiter(7L), false)));
        when(dateien.speichereBild(any())).thenReturn("/api/images/neu.jpg");
        when(bildAblage.save(any())).thenAnswer(inv -> {
            AnfrageNotizBild b = inv.getArgument(0);
            assertEquals("image/jpeg", b.getDateityp());
            assertEquals(5L, b.getNotiz().getId());
            b.setId(13L);
            b.setErstelltAm(LocalDateTime.of(2026, 9, 1, 9, 0));
            return b;
        });

        mvc.perform(multipart("/api/anfragen/1/notizen/5/bilder").file(foto).principal(max))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"id":13,"url":"/api/images/neu.jpg","thumbnailUrl":"/api/dokumente/neu.jpg/thumbnail",
                         "originalDateiname":"Baustelle.jpg","erstelltAm":"2026-09-01T09:00:00"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void bildHochladenUeberFremdeAnfrageGibt404() throws Exception {
        when(notizAblage.findById(5L)).thenReturn(Optional.of(notiz(5L, mitarbeiter(7L), false)));

        mvc.perform(multipart("/api/anfragen/2/notizen/5/bilder").file(foto).principal(max))
                .andExpect(status().isNotFound());
        verifyNoInteractions(dateien, bildAblage);
    }

    @Test
    void bildAnFremdePrivateNotizHochladenGibt403() throws Exception {
        maxIstAngemeldet();
        when(notizAblage.findById(5L)).thenReturn(Optional.of(notiz(5L, mitarbeiter(3L), true)));

        mvc.perform(multipart("/api/anfragen/1/notizen/5/bilder").file(foto).principal(max))
                .andExpect(status().isForbidden());
        verifyNoInteractions(dateien, bildAblage);
    }

    @Test
    void bildLoeschenMitFalscherNotizGibt400() throws Exception {
        when(bildAblage.findById(11L)).thenReturn(Optional.of(bild(11L, notiz(5L, mitarbeiter(7L), false))));

        mvc.perform(delete("/api/anfragen/1/notizen/6/bilder/11").principal(max))
                .andExpect(status().isBadRequest());
        verify(bildAblage, never()).delete(any());
        verifyNoInteractions(dateien);
    }

    @Test
    void bildLoeschenUeberFremdeAnfrageGibt404() throws Exception {
        when(bildAblage.findById(11L)).thenReturn(Optional.of(bild(11L, notiz(5L, mitarbeiter(7L), false))));

        mvc.perform(delete("/api/anfragen/2/notizen/5/bilder/11").principal(max))
                .andExpect(status().isNotFound());
        verify(bildAblage, never()).delete(any());
        verifyNoInteractions(dateien);
    }

    @Test
    void bildEinerFremdenPrivatenNotizLoeschenGibt403() throws Exception {
        maxIstAngemeldet();
        when(bildAblage.findById(11L)).thenReturn(Optional.of(bild(11L, notiz(5L, mitarbeiter(3L), true))));

        mvc.perform(delete("/api/anfragen/1/notizen/5/bilder/11").principal(max))
                .andExpect(status().isForbidden());
        verify(bildAblage, never()).delete(any());
        verifyNoInteractions(dateien);
    }

    @Test
    void bildLoeschenEntferntEintragAuchWennDieDateiKlemmt() throws Exception {
        maxIstAngemeldet();
        var bild = bild(11L, notiz(5L, mitarbeiter(7L), false));
        when(bildAblage.findById(11L)).thenReturn(Optional.of(bild));
        doThrow(new RuntimeException("Datei gesperrt")).when(dateien).loescheBild("/api/images/abc.jpg");

        mvc.perform(delete("/api/anfragen/1/notizen/5/bilder/11").principal(max)).andExpect(status().isOk());

        verify(dateien).loescheBild("/api/images/abc.jpg");
        verify(bildAblage).delete(bild);
    }
}
