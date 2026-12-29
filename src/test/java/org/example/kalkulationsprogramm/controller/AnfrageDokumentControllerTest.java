package org.example.kalkulationsprogramm.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.example.kalkulationsprogramm.domain.AnfrageDokument;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageDokumentResponseDto;
import org.example.kalkulationsprogramm.mapper.AnfrageDokumentMapper;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.dateistaende.DokumentStaende;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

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

/** Dokumente einer Anfrage unter {@code /api/anfragen}. */
class AnfrageDokumentControllerTest {

    private static AnfrageDokumentController neuerController(AngemeldeterMitarbeiterService angemeldet,
            DateiSpeicherService dateiSpeicher) {
        return neuerController(angemeldet, dateiSpeicher, mock(DokumentStaende.class));
    }

    private static AnfrageDokumentController neuerController(AngemeldeterMitarbeiterService angemeldet,
            DateiSpeicherService dateiSpeicher, DokumentStaende staende) {
        return new AnfrageDokumentController(dateiSpeicher, angemeldet, new AnfrageDokumentMapper(dateiSpeicher),
                staende);
    }

    private static Mitarbeiter mitarbeiter(long id) {
        var m = new Mitarbeiter();
        m.setId(id);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        return m;
    }

    @Test
    void dokumentHochladenSpeichertAngemeldetenMitarbeiterAlsHochlader() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        DateiSpeicherService dateiSpeicher = mock(DateiSpeicherService.class);
        AnfrageDokumentController controller = neuerController(angemeldet, dateiSpeicher);
        var max = mitarbeiter(7L);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.of(max));
        when(dateiSpeicher.speichereAnfragesDatei(any(), eq(1L), any(), any())).thenAnswer(inv -> gespeichertesDokument());
        var datei = new MockMultipartFile("datei", "plan.pdf", "application/pdf", "data".getBytes());

        var antwort = controller.uploadDokument(1L, List.of(datei), null, false, auth);

        assertEquals(200, antwort.getStatusCode().value());
        verify(dateiSpeicher).speichereAnfragesDatei(datei, 1L,
                DokumentGruppe.DIVERSE_DOKUMENTE, max);
    }

    @Test
    void dokumentHochladenOhneZugeordnetenMitarbeiterSpeichertOhneHochlader() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        DateiSpeicherService dateiSpeicher = mock(DateiSpeicherService.class);
        AnfrageDokumentController controller = neuerController(angemeldet, dateiSpeicher);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.empty());
        when(dateiSpeicher.speichereAnfragesDatei(any(), eq(1L), any(), any())).thenAnswer(inv -> gespeichertesDokument());
        var datei = new MockMultipartFile("datei", "foto.jpg", "image/jpeg", "data".getBytes());

        var antwort = controller.uploadDokument(1L, List.of(datei),
                DokumentGruppe.BILDER, false, auth);

        assertEquals(200, antwort.getStatusCode().value());
        verify(dateiSpeicher).speichereAnfragesDatei(datei, 1L,
                DokumentGruppe.BILDER, null);
    }

    @ParameterizedTest
    @ValueSource(strings = { "xlsx", "xls", "xlsm", "xlsb", "sza", "tcd", "XLSX" })
    void tabellenUndZeichnungenBekommenNetzwerkPfadZumDirektenOeffnen(String endung) {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        DateiSpeicherService dateiSpeicher = mock(DateiSpeicherService.class);
        AnfrageDokumentController controller = neuerController(angemeldet, dateiSpeicher);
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

        var antwort = controller.uploadDokument(1L, List.of(datei), null, false, auth);

        assertEquals(200, antwort.getStatusCode().value());
        assertEquals("\\\\SERVER\\Zeichnungen\\abc_Kalkulation_Mustermann." + endung,
                erstesDokument(antwort).getNetzwerkPfad());
    }

    @Test
    void pdfBekommtKeinenNetzwerkPfad() {
        AngemeldeterMitarbeiterService angemeldet = mock(AngemeldeterMitarbeiterService.class);
        DateiSpeicherService dateiSpeicher = mock(DateiSpeicherService.class);
        AnfrageDokumentController controller = neuerController(angemeldet, dateiSpeicher);
        var auth = mock(Authentication.class);
        when(angemeldet.handelnderMitarbeiter(auth)).thenReturn(Optional.empty());
        when(dateiSpeicher.speichereAnfragesDatei(any(), eq(1L), any(), any())).thenAnswer(inv -> gespeichertesDokument());
        var datei = new MockMultipartFile("datei", "plan.pdf", "application/pdf", "data".getBytes());

        var antwort = controller.uploadDokument(1L, List.of(datei), null, false, auth);

        assertEquals(200, antwort.getStatusCode().value());
        assertNull(erstesDokument(antwort).getNetzwerkPfad());
        verify(dateiSpeicher, never()).holeNetzwerkPfad(any());
    }

    private static AnfrageDokumentResponseDto erstesDokument(
            ResponseEntity<?> antwort) {
        return (AnfrageDokumentResponseDto) ((List<?>) antwort.getBody()).get(0);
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
    private final DokumentStaende staende = mock(DokumentStaende.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(neuerController(
            mock(AngemeldeterMitarbeiterService.class), dateien, staende)).build();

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
                        "geschaeftsdokumentart", "rechnungsbetrag", "bezahlt", "netzwerkPfad", "staendeMoeglich",
                        "staendeAktiv")))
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

    /** Ein Zeitlimit an der Sperre ist kein „nicht gefunden“: Der Nutzer soll es noch einmal versuchen. */
    @Test
    void dokumentLoeschenWaehrendGesichertWirdGibt409() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Warte kurz")).when(dateien).loescheAnfrageDatei(5L);

        mvc.perform(delete("/api/anfragen/1/dokumente/5")).andExpect(status().isConflict());
    }

    @Test
    void hochladenUndListeZeigenFruehereStaende() throws Exception {
        var tabelle = dokument(new AnfrageDokument(), 1L, "Kalkulation.xlsx", null, null);
        when(dateien.speichereAnfragesDatei(any(), eq(1L), any(), any())).thenReturn(tabelle);
        when(dateien.holeDokumenteZuAnfrage(1L)).thenReturn(List.of(tabelle));
        doAnswer(inv -> markiere(inv.getArgument(1))).when(staende).nachHochladen(eq(true), any());
        doAnswer(inv -> markiere(inv.getArgument(0))).when(staende).ergaenze(any());

        mvc.perform(multipart("/api/anfragen/1/dokumente").file(pdf("Kalkulation.xlsx")).param("staende", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].staendeMoeglich").value(true))
                .andExpect(jsonPath("$[0].staendeAktiv").value(true));
        mvc.perform(get("/api/anfragen/1/dokumente"))
                .andExpect(jsonPath("$[0].staendeAktiv").value(true));
        mvc.perform(multipart("/api/anfragen/1/dokumente").file(pdf("Kalkulation.xlsx")))
                .andExpect(status().isOk());
        verify(staende).nachHochladen(eq(false), any());
    }

    private static Object markiere(Collection<AnfrageDokumentResponseDto> dtos) {
        dtos.forEach(d -> {
            d.setStaendeMoeglich(true);
            d.setStaendeAktiv(true);
        });
        return null;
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

    /** E-Rechnungen entstehen nur noch im Dokument-Editor, nicht aus hochgeladenen PDFs. */
    @ParameterizedTest
    @ValueSource(strings = { "zugferd/extract", "zugferd/extract-ai", "1/zugferd" })
    void alteZugferdUploadWegeGibtEsNichtMehr(String pfad) throws Exception {
        mvc.perform(multipart("/api/anfragen/" + pfad).file(pdf("a.pdf"))
                        .file(new MockMultipartFile("zugferdDaten", "", "application/json", "{}".getBytes())))
                .andExpect(status().isNotFound());
    }
}
