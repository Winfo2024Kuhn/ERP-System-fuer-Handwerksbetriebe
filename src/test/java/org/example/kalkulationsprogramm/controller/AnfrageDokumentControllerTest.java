package org.example.kalkulationsprogramm.controller;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.exception.FirmenstammdatenUnvollstaendigException;
import org.example.kalkulationsprogramm.mapper.AnfrageDokumentMapper;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.PdfAiExtractorService;
import org.example.kalkulationsprogramm.service.ZugferdErstellService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dokumente einer Anfrage und E-Rechnung (ZUGFeRD) unter {@code /api/anfragen}. */
class AnfrageDokumentControllerTest {

    private static AnfrageDokumentController neuerController(AngemeldeterMitarbeiterService angemeldet,
            DateiSpeicherService dateiSpeicher, ZugferdErstellService zugferdErstellService) {
        return neuerController(angemeldet, dateiSpeicher, zugferdErstellService,
                mock(ZugferdExtractorService.class), mock(PdfAiExtractorService.class));
    }

    private static AnfrageDokumentController neuerController(AngemeldeterMitarbeiterService angemeldet,
            DateiSpeicherService dateiSpeicher, ZugferdErstellService zugferdErstellService,
            ZugferdExtractorService zugferdExtractorService, PdfAiExtractorService pdfAiExtractorService) {
        return new AnfrageDokumentController(dateiSpeicher, zugferdErstellService, zugferdExtractorService,
                pdfAiExtractorService, angemeldet, new AnfrageDokumentMapper(dateiSpeicher));
    }

    private static Mitarbeiter mitarbeiter(long id) {
        var m = new Mitarbeiter();
        m.setId(id);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        return m;
    }

    @Test
    void erzeugeZugferdReichtFehlendeFirmendatenDurch() {
        ZugferdErstellService zugferdErstellService = mock(ZugferdErstellService.class);
        AnfrageDokumentController controller = neuerController(mock(AngemeldeterMitarbeiterService.class),
                mock(DateiSpeicherService.class), zugferdErstellService);
        when(zugferdErstellService.erzeuge(anyString(), any()))
                .thenThrow(new FirmenstammdatenUnvollstaendigException("die E-Rechnung", List.of("Ort")));
        MockMultipartFile pdf = new MockMultipartFile("datei", "a.pdf", "application/pdf", new byte[] { 1 });

        assertThrows(FirmenstammdatenUnvollstaendigException.class,
                () -> controller.erzeugeZugferd(1L, pdf, new ZugferdDaten()));
    }

    @Test
    void erzeugeZugferdMeldetAndereFehlerMitText() {
        ZugferdErstellService zugferdErstellService = mock(ZugferdErstellService.class);
        AnfrageDokumentController controller = neuerController(mock(AngemeldeterMitarbeiterService.class),
                mock(DateiSpeicherService.class), zugferdErstellService);
        when(zugferdErstellService.erzeuge(anyString(), any()))
                .thenThrow(new RuntimeException("ZUGFeRD Erstellung fehlgeschlagen"));
        MockMultipartFile pdf = new MockMultipartFile("datei", "a.pdf", "application/pdf", new byte[] { 1 });

        ResponseEntity<?> response = controller.erzeugeZugferd(1L, pdf, new ZugferdDaten());

        assertEquals(400, response.getStatusCode().value());
        assertEquals(Map.of("message", "Die E-Rechnung konnte nicht erstellt werden."), response.getBody());
    }

    @Test
    void dokumentHochladenSpeichertAngemeldetenMitarbeiterAlsHochlader() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        DateiSpeicherService dateiSpeicher = mock(DateiSpeicherService.class);
        AnfrageDokumentController controller = uploadController(angemeldet, dateiSpeicher);
        var max = mitarbeiter(7L);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.of(max));
        when(dateiSpeicher.speichereAnfragesDatei(any(), eq(1L), any(), any())).thenAnswer(inv -> gespeichertesDokument());
        var datei = new MockMultipartFile("datei", "plan.pdf", "application/pdf", "data".getBytes());

        var antwort = controller.uploadDokument(1L, List.of(datei), null, auth);

        assertEquals(200, antwort.getStatusCode().value());
        verify(dateiSpeicher).speichereAnfragesDatei(datei, 1L,
                DokumentGruppe.DIVERSE_DOKUMENTE, max);
    }

    @Test
    void dokumentHochladenOhneZugeordnetenMitarbeiterSpeichertOhneHochlader() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        DateiSpeicherService dateiSpeicher = mock(DateiSpeicherService.class);
        AnfrageDokumentController controller = uploadController(angemeldet, dateiSpeicher);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.empty());
        when(dateiSpeicher.speichereAnfragesDatei(any(), eq(1L), any(), any())).thenAnswer(inv -> gespeichertesDokument());
        var datei = new MockMultipartFile("datei", "foto.jpg", "image/jpeg", "data".getBytes());

        var antwort = controller.uploadDokument(1L, List.of(datei),
                DokumentGruppe.BILDER, auth);

        assertEquals(200, antwort.getStatusCode().value());
        verify(dateiSpeicher).speichereAnfragesDatei(datei, 1L,
                DokumentGruppe.BILDER, null);
    }

    @ParameterizedTest
    @ValueSource(strings = { "xlsx", "xls", "xlsm", "xlsb", "sza", "tcd", "XLSX" })
    void tabellenUndZeichnungenBekommenNetzwerkPfadZumDirektenOeffnen(String endung) {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        DateiSpeicherService dateiSpeicher = mock(DateiSpeicherService.class);
        AnfrageDokumentController controller = uploadController(angemeldet, dateiSpeicher);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.empty());
        var dokument = gespeichertesDokument();
        dokument.setOriginalDateiname("Kalkulation_Mustermann." + endung);
        dokument.setGespeicherterDateiname("abc_Kalkulation_Mustermann." + endung);
        when(dateiSpeicher.speichereAnfragesDatei(any(), eq(1L), any(), any())).thenReturn(dokument);
        when(dateiSpeicher.holeNetzwerkPfad("abc_Kalkulation_Mustermann." + endung))
                .thenReturn("\\\\SERVER\\Zeichnungen\\abc_Kalkulation_Mustermann." + endung);
        var datei = new MockMultipartFile("datei", "Kalkulation_Mustermann." + endung,
                "application/octet-stream", "data".getBytes());

        var antwort = controller.uploadDokument(1L, List.of(datei), null, auth);

        assertEquals(200, antwort.getStatusCode().value());
        assertEquals("\\\\SERVER\\Zeichnungen\\abc_Kalkulation_Mustermann." + endung,
                erstesDokument(antwort).getNetzwerkPfad());
    }

    @Test
    void pdfBekommtKeinenNetzwerkPfad() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        DateiSpeicherService dateiSpeicher = mock(DateiSpeicherService.class);
        AnfrageDokumentController controller = uploadController(angemeldet, dateiSpeicher);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.empty());
        when(dateiSpeicher.speichereAnfragesDatei(any(), eq(1L), any(), any())).thenAnswer(inv -> gespeichertesDokument());
        var datei = new MockMultipartFile("datei", "plan.pdf", "application/pdf", "data".getBytes());

        var antwort = controller.uploadDokument(1L, List.of(datei), null, auth);

        assertEquals(200, antwort.getStatusCode().value());
        assertNull(erstesDokument(antwort).getNetzwerkPfad());
        verify(dateiSpeicher, never()).holeNetzwerkPfad(any());
    }

    private static AnfrageDokumentResponseDto erstesDokument(
            ResponseEntity<?> antwort) {
        return (AnfrageDokumentResponseDto) ((List<?>) antwort.getBody()).get(0);
    }

    private AnfrageDokumentController uploadController(AngemeldeterMitarbeiterService angemeldet,
            DateiSpeicherService dateiSpeicher) {
        return neuerController(angemeldet, dateiSpeicher, mock(ZugferdErstellService.class));
    }

    private static AnfrageDokument gespeichertesDokument() {
        var dokument = new AnfrageDokument();
        dokument.setId(5L);
        dokument.setOriginalDateiname("plan.pdf");
        dokument.setGespeicherterDateiname("abc_plan.pdf");
        return dokument;
    }

    // ==================== Dokumente über HTTP: Felder, Filter, Sortierung ====================

    private final DateiSpeicherService dateien = mock(DateiSpeicherService.class);
    private final ZugferdErstellService zugferdErsteller = mock(ZugferdErstellService.class);
    private final ZugferdExtractorService zugferdLeser = mock(ZugferdExtractorService.class);
    private final PdfAiExtractorService kiLeser = mock(PdfAiExtractorService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(neuerController(
            mock(AngemeldeterMitarbeiterService.class), dateien, zugferdErsteller, zugferdLeser, kiLeser)).build();

    private static <T extends AnfrageDokument> T dokument(T dokument, long id, String name, String typ, LocalDate datum) {
        dokument.setId(id);
        dokument.setOriginalDateiname(name);
        dokument.setGespeicherterDateiname("abc_" + id);
        dokument.setDateityp(typ);
        dokument.setUploadDatum(datum);
        return dokument;
    }

    private static AnfrageGeschaeftsdokument angebot(long id, String name, LocalDate datum) {
        var angebot = dokument(new AnfrageGeschaeftsdokument(), id, name, "application/pdf", datum);
        angebot.setDokumentid("AN-2026-1");
        angebot.setGeschaeftsdokumentart("Angebot");
        angebot.setBruttoBetrag(new BigDecimal("119.00"));
        return angebot;
    }

    /** Geschäftsdokumente immer, sonst nur PDFs mit „Zeichnung“ oder „Entwurf“ im Namen. */
    @Test
    void emailDokumenteLiefertNurVersendbare() throws Exception {
        var tag = LocalDate.of(2026, 9, 1);
        when(dateien.holeDokumenteZuAnfrage(1L)).thenReturn(List.of(
                angebot(1L, "a.pdf", tag),
                dokument(new AnfrageDokument(), 2L, "b_Zeichnung.PDF", null, tag),
                dokument(new AnfrageDokument(), 3L, "c_entwurf", "application/pdf", tag),
                dokument(new AnfrageDokument(), 4L, "d_zeichnung.pdf.html", null, tag),
                dokument(new AnfrageDokument(), 5L, "Zeichnung.jpg", "image/jpeg", tag),
                dokument(new AnfrageDokument(), 6L, "Rechnung.pdf", "application/pdf", tag),
                dokument(new AnfrageDokument(), 7L, null, "application/pdf", tag)));

        mvc.perform(get("/api/anfragen/1/email-dokumente"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(1, 2, 3, 4)));
    }

    /** Neueste zuerst, am selben Tag nach Name (Groß-/Kleinschreibung und Umlaute egal); ohne Datum ganz oben. */
    @Test
    void emailDokumenteSindNachDatumUndNameSortiert() throws Exception {
        when(dateien.holeDokumenteZuAnfrage(1L)).thenReturn(List.of(
                angebot(1L, "alt.pdf", LocalDate.of(2026, 8, 1)),
                angebot(2L, "Zaun.pdf", LocalDate.of(2026, 9, 1)),
                angebot(3L, "äste.pdf", LocalDate.of(2026, 9, 1)),
                angebot(4L, "Balkon.pdf", LocalDate.of(2026, 9, 1)),
                angebot(5L, "ohne-datum.pdf", null)));

        mvc.perform(get("/api/anfragen/1/email-dokumente"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(5, 3, 4, 2, 1)));
    }

    @Test
    void dokumentListeLiefertGenauDieBekanntenFelder() throws Exception {
        var angebot = angebot(1L, "Angebot.pdf", LocalDate.of(2026, 9, 1));
        angebot.setEmailVersandDatum(LocalDate.of(2026, 9, 2));
        when(dateien.holeDokumenteZuAnfrage(1L)).thenReturn(List.of(angebot));

        // Datumsformat hängt am Mapper der Anwendung, deshalb hier nur die übrigen Felder als Ganzes.
        mvc.perform(get("/api/anfragen/1/dokumente"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].keys()", containsInAnyOrder("id", "originalDateiname",
                        "gespeicherterDateiname", "dateityp", "url", "thumbnailUrl", "dokumentGruppe", "uploadDatum",
                        "emailVersandDatum", "anrede", "rechnungsnummer", "rechnungsdatum", "faelligkeitsdatum",
                        "geschaeftsdokumentart", "rechnungsbetrag", "bezahlt", "netzwerkPfad")))
                .andExpect(jsonPath("$[0].url").value("/api/dokumente/abc_1"))
                .andExpect(jsonPath("$[0].thumbnailUrl").value(nullValue()))
                .andExpect(jsonPath("$[0].dokumentGruppe").value("DIVERSE_DOKUMENTE"))
                .andExpect(jsonPath("$[0].uploadDatum").exists())
                .andExpect(jsonPath("$[0].emailVersandDatum").exists())
                .andExpect(jsonPath("$[0].rechnungsnummer").value("AN-2026-1"))
                .andExpect(jsonPath("$[0].geschaeftsdokumentart").value("Angebot"))
                .andExpect(jsonPath("$[0].rechnungsbetrag").value(119.00));
    }

    @Test
    void dokumentListeFiltertNachGruppeUndNurBilderHabenVorschau() throws Exception {
        var perTyp = dokument(new AnfrageDokument(), 1L, "foto", "image/jpeg", null);
        perTyp.setDokumentGruppe(DokumentGruppe.BILDER);
        var perEndung = dokument(new AnfrageDokument(), 2L, "FOTO.PNG", null, null);
        perEndung.setDokumentGruppe(DokumentGruppe.BILDER);
        var plan = dokument(new AnfrageDokument(), 3L, "plan.pdf", "application/pdf", null);
        when(dateien.holeDokumenteZuAnfrage(1L)).thenReturn(List.of(perTyp, perEndung, plan));

        mvc.perform(get("/api/anfragen/1/dokumente").param("gruppe", "BILDER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(1, 2)))
                .andExpect(jsonPath("$[0].thumbnailUrl").value("/api/dokumente/abc_1/thumbnail"))
                .andExpect(jsonPath("$[1].thumbnailUrl").value("/api/dokumente/abc_2/thumbnail"));
        mvc.perform(get("/api/anfragen/1/dokumente"))
                .andExpect(jsonPath("$[*].id", contains(1, 2, 3)))
                .andExpect(jsonPath("$[2].thumbnailUrl").value(nullValue()));
    }

    @Test
    void nichtErreichbarerNetzwerkPfadKipptDieListeNicht() throws Exception {
        when(dateien.holeDokumenteZuAnfrage(1L)).thenReturn(List.of(
                dokument(new AnfrageDokument(), 1L, "Halle.sza", null, null)));
        when(dateien.holeNetzwerkPfad("abc_1")).thenThrow(new RuntimeException("Laufwerk nicht erreichbar"));

        mvc.perform(get("/api/anfragen/1/dokumente"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].netzwerkPfad").value(nullValue()));
    }

    @Test
    void dokumentLoeschenGibt204UndUnbekanntes404() throws Exception {
        doThrow(new RuntimeException("nicht gefunden")).when(dateien).loescheAnfrageDatei(9L);

        mvc.perform(delete("/api/anfragen/1/dokumente/5")).andExpect(status().isNoContent());
        mvc.perform(delete("/api/anfragen/1/dokumente/9")).andExpect(status().isNotFound());

        verify(dateien).loescheAnfrageDatei(5L);
    }

    @Test
    void hochladenMitSpeicherfehlerGibt500OhneInhalt() throws Exception {
        when(dateien.speichereAnfragesDatei(any(), eq(1L), any(), any())).thenThrow(new RuntimeException("Platte voll"));

        mvc.perform(multipart("/api/anfragen/1/dokumente").file(pdf("plan.pdf")))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(""));
    }

    private static MockMultipartFile pdf(String name) {
        return new MockMultipartFile("datei", name, "application/pdf", new byte[] { 1 });
    }

    @Test
    void zugferdAuslesenReichtDateinamenDurch() throws Exception {
        var daten = new ZugferdDaten();
        daten.setGeschaeftsdokumentart("Rechnung");
        when(zugferdLeser.extract(anyString(), eq("a.pdf"))).thenReturn(daten);

        mvc.perform(multipart("/api/anfragen/zugferd/extract").file(pdf("a.pdf")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geschaeftsdokumentart").value("Rechnung"));
    }

    @ParameterizedTest
    @CsvSource({ "AB_12.pdf, Auftragsbestätigung", "Auftragsbestaetigung.pdf, Auftragsbestätigung",
            "Halle.pdf, Angebot" })
    void kiAuslesenOhneDokumentartNimmtSieAusDemDateinamen(String name, String art) throws Exception {
        when(kiLeser.analyze(anyString(), eq("Angebot"))).thenReturn(Optional.of(new ZugferdDaten()));

        mvc.perform(multipart("/api/anfragen/zugferd/extract-ai").file(pdf(name)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geschaeftsdokumentart").value(art));
        verifyNoInteractions(zugferdLeser);
    }

    @Test
    void kiAuslesenOhneErgebnisFaelltAufZugferdZurueck() throws Exception {
        var daten = new ZugferdDaten();
        daten.setGeschaeftsdokumentart("Angebot");
        when(kiLeser.analyze(anyString(), eq("Rechnung"))).thenReturn(Optional.empty());
        when(zugferdLeser.extract(anyString(), eq("a.pdf"))).thenReturn(daten);

        mvc.perform(multipart("/api/anfragen/zugferd/extract-ai").file(pdf("a.pdf")).param("dokumentTyp", "Rechnung"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geschaeftsdokumentart").value("Angebot"));
        verify(kiLeser).analyze(anyString(), eq("Rechnung"));
    }

    @Test
    void erzeugeZugferdSpeichertErgebnisOhnePositionenUndRaeumtTempDateiAuf() throws Exception {
        var ergebnis = Files.createTempFile("zugferd-test-", ".pdf");
        var daten = new ZugferdDaten();
        when(zugferdErsteller.erzeuge(anyString(), eq(daten))).thenReturn(ergebnis);
        when(dateien.speichereAnfragesZugferdDatei(ergebnis, "a.pdf", 1L, daten))
                .thenReturn(angebot(8L, "a.pdf", null));

        var antwort = neuerController(mock(AngemeldeterMitarbeiterService.class), dateien, zugferdErsteller)
                .erzeugeZugferd(1L, pdf("a.pdf"), daten);

        assertEquals(201, antwort.getStatusCode().value());
        assertEquals(8L, ((AnfrageDokumentResponseDto) antwort.getBody()).getId());
        assertEquals(List.of(), daten.getArtikelPositionen());
        assertEquals(List.of(), daten.getAbzuege());
        assertEquals(List.of(), daten.getVorrechnungen());
        assertFalse(Files.exists(ergebnis));
    }
}
