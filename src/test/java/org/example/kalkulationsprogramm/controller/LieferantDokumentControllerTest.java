package org.example.kalkulationsprogramm.controller;

import org.mockito.Mockito;
import tools.jackson.databind.ObjectMapper;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.EmailAttachmentProcessingService;
import org.example.kalkulationsprogramm.service.DokumentAnalyseService;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.dokumentanalyse.BelegVerknuepfung;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import jakarta.persistence.EntityNotFoundException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@WebMvcTest(LieferantDokumentController.class)
@AutoConfigureMockMvc(addFilters = false)
class LieferantDokumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LieferantDokumentRepository dokumentRepository;

    @MockitoBean
    private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;

    @MockitoBean
    private LieferantDokumentService dokumentService;

    @MockitoBean
    private DokumentAnalyseService analyseService;

    @MockitoBean
    private BelegVerknuepfung verknuepfung;

    @MockitoBean
    private EmailRepository emailRepository;

    @MockitoBean
    private EmailAttachmentProcessingService emailAttachmentProcessingService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre freigabeSperre;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz wareneingang;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.dokumentanalyse.AngabenSperre angabenSperre;

    @MockitoBean
    private DatensatzLockService dokumentLockService;

    @MockitoBean
    private LieferantDokumentZugriffService zugriffService;

    @MockitoBean
    private LieferantDokumentDateiService dokumentDateiService;

    /** Echte Dateisuche hinter dem Mock; die Ordner liegen unter {@code uploadDir} wie im Standard-Setup. */
    private void dateisucheUnter(Path uploadDir) {
        var echt = new LieferantDokumentDateiService(uploadDir.toString(), uploadDir.toString(),
                uploadDir.resolve("attachments").toString(),
                uploadDir.resolve("attachments").resolve("lieferanten").toString(),
                Mockito.mock(EmailAttachmentRepository.class));
        given(dokumentDateiService.findeDatei(any())).willAnswer(aufruf -> echt.findeDatei(aufruf.getArgument(0)));
    }

    /**
     * MockMvc-Tests laufen mit `addFilters = false`, daher wird der
     * `Authentication`-Parameter im Controller nicht aus dem SecurityContext
     * aufgeloest. Wir setzen den Auth-Token deshalb direkt als Request-
     * Principal — Springs ServletRequestMethodArgumentResolver liest den von
     * dort, weil UsernamePasswordAuthenticationToken auch java.security.Principal
     * implementiert.
     */
    private UsernamePasswordAuthenticationToken testAuth() {
        FrontendUserPrincipal principal = new FrontendUserPrincipal(
                42L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(FrontendUserRole.ADMIN));
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    @BeforeEach
    void mockLockHeld() {
        given(dokumentLockService.isHeldBy(any(SperrbarerTyp.class), anyLong(), anyLong())).willReturn(true);
        // Die Rechte-Logik selbst prüft LieferantDokumentRechteSecurityTest; hier darf der Aufrufer alles sehen.
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(java.util.EnumSet.allOf(LieferantDokumentTyp.class)));
        given(zugriffService.beschraenkeDokument(any(), any()))
                .willAnswer(aufruf -> Optional.ofNullable(aufruf.getArgument(0)));
    }

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("PUT /api/lieferant-dokumente/{dokumentId}")
    class UpdateDokument {

        @Test
        @DisplayName("Aktualisiert Dokument erfolgreich")
        void aktualisiertDokumentErfolgreich() throws Exception {
            LieferantDokument dokument = new LieferantDokument();
            dokument.setId(1L);
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setId(1L);
            dokument.setGeschaeftsdaten(gd);
            gd.setDokument(dokument);

            given(dokumentRepository.findById(1L)).willReturn(Optional.of(dokument));
            given(geschaeftsdokumentRepository.save(any())).willReturn(gd);
            given(dokumentRepository.save(any())).willReturn(dokument);

            LieferantDokumentDto.Response response = new LieferantDokumentDto.Response();
            response.setId(1L);
            given(dokumentService.getDokumentById(1L)).willReturn(response);

            String body = """
                    {
                        "typ": "RECHNUNG",
                        "geschaeftsdaten": {
                            "dokumentNummer": "RE-001",
                            "betragBrutto": 1190.00
                        }
                    }
                    """;

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1));

            // Geänderte Nummern sofort für die Dokumentenkette nutzen
            verify(verknuepfung).performRelink(dokument);
        }

        @Test
        @DisplayName("Schreibt das Auslesen zu lange am Beleg: verständliche Meldung, nichts gespeichert")
        void auslesenHaeltDenBelegZuLange() throws Exception {
            rechnungMitNummer("RE-001");
            org.mockito.Mockito.doThrow(new org.springframework.dao.CannotAcquireLockException("belegt"))
                    .when(angabenSperre).sperreUndLadeNeu(any());

            mockMvc.perform(put("/api/lieferant-dokumente/1").principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"typ\": \"RECHNUNG\", \"geschaeftsdaten\": {\"betragBrutto\": 191.00}}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(
                            "Das Dokument wird gerade ausgelesen. Bitte versuch es gleich noch einmal."));

            verify(dokumentRepository, org.mockito.Mockito.never()).save(any());
        }

        @Test
        @DisplayName("Art hat sich beim Warten geändert und ist nicht mehr sichtbar: 404, nichts gespeichert")
        void artNachDemWartenNichtMehrSichtbar() throws Exception {
            LieferantDokument dokument = rechnungMitNummer("RE-001");
            given(zugriffService.sichtbareTypen(any(), any()))
                    .willReturn(Optional.of(java.util.EnumSet.of(LieferantDokumentTyp.RECHNUNG)));
            org.mockito.Mockito.doAnswer(a -> {
                dokument.setTyp(LieferantDokumentTyp.GUTSCHRIFT);
                return null;
            }).when(angabenSperre).sperreUndLadeNeu(any());

            mockMvc.perform(put("/api/lieferant-dokumente/1").principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"betragBrutto\": 191.00}}"))
                    .andExpect(status().isNotFound());

            verify(dokumentRepository, org.mockito.Mockito.never()).save(any());
            verify(geschaeftsdokumentRepository, org.mockito.Mockito.never()).save(any());
        }

        private LieferantDokument rechnungMitNummer(String nummer) {
            LieferantDokument dokument = new LieferantDokument();
            dokument.setId(1L);
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setId(1L);
            gd.setDokumentNummer(nummer);
            dokument.setGeschaeftsdaten(gd);
            gd.setDokument(dokument);
            given(dokumentRepository.findById(1L)).willReturn(Optional.of(dokument));
            given(geschaeftsdokumentRepository.save(any())).willReturn(gd);
            given(dokumentRepository.save(any())).willReturn(dokument);
            LieferantDokumentDto.Response response = new LieferantDokumentDto.Response();
            response.setId(1L);
            given(dokumentService.getDokumentById(1L)).willReturn(response);
            return dokument;
        }

        /** Sonst stiegen die Projektkosten um die Gutschrift, statt zu sinken. */
        @Test
        @DisplayName("Rechnung wird zur Gutschrift: Beträge und Anteile bekommen ein Minus")
        void rechnungWirdGutschrift() throws Exception {
            LieferantDokument dok = new LieferantDokument();
            dok.setId(1L);
            dok.setTyp(LieferantDokumentTyp.RECHNUNG);
            var anteil = new org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil();
            anteil.setDokument(dok);
            anteil.setAbsoluterBetrag(new java.math.BigDecimal("200.00"));
            anteil.setBerechneterBetrag(new java.math.BigDecimal("200.00"));
            dok.getProjektAnteile().add(anteil);
            given(dokumentRepository.findById(1L)).willReturn(Optional.of(dok));

            mockMvc.perform(put("/api/lieferant-dokumente/1").principal(testAuth())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"typ\":\"GUTSCHRIFT\",\"geschaeftsdaten\":{\"betragBrutto\":200.00}}"));

            assertEquals(0, new java.math.BigDecimal("-200").compareTo(dok.getGeschaeftsdaten().getBetragBrutto()));
            assertEquals(0, new java.math.BigDecimal("-200").compareTo(anteil.getAbsoluterBetrag()));
            assertEquals(0, new java.math.BigDecimal("-200").compareTo(anteil.getBerechneterBetrag()));
        }

        @Test
        @DisplayName("Schon kontrollierter Lieferschein bleibt ein Lieferschein: 409 mit Meldung, nichts gespeichert")
        void kontrollierterLieferscheinBehaeltSeineArt() throws Exception {
            LieferantDokument dokument = rechnungMitNummer("LS-1");
            dokument.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
            org.mockito.Mockito.doThrow(new org.springframework.web.server.ResponseStatusException(
                            org.springframework.http.HttpStatus.CONFLICT, "Diese Lieferung wurde schon kontrolliert."))
                    .when(wareneingang).pruefeArtwechsel(dokument, LieferantDokumentTyp.SONSTIG);

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"typ\": \"SONSTIG\"}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Diese Lieferung wurde schon kontrolliert."));

            assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
            verify(dokumentRepository, never()).save(any());
        }

        @Test
        @DisplayName("Nur 'bezahlt' geändert: Kette bleibt unangetastet")
        void ohneKettenAenderungKeinRelink() throws Exception {
            rechnungMitNummer("RE-001");

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"dokumentNummer\": \"RE-001\", \"bezahlt\": true}}"))
                    .andExpect(status().isOk());

            verify(verknuepfung, never()).performRelink(any());
        }

        @Test
        @DisplayName("Haken 'Bereits bezahlt' raus: auch automatisch erkanntes 'bereits gezahlt' wird false")
        void hakenRausSetztBeideFlagsZurueck() throws Exception {
            LieferantDokument dokument = rechnungMitNummer("RE-001");
            LieferantGeschaeftsdokument gd = dokument.getGeschaeftsdaten();
            gd.setBezahlt(true);
            gd.setBereitsGezahlt(true);

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"dokumentNummer\": \"RE-001\", \"bezahlt\": false}}"))
                    .andExpect(status().isOk());

            assertThat(gd.getBezahlt()).isFalse();
            assertThat(gd.getBereitsGezahlt()).isFalse();
        }

        @Test
        @DisplayName("Haken 'Bereits bezahlt' rein: automatisch erkanntes 'bereits gezahlt' bleibt")
        void hakenReinLaesstBereitsGezahltUnveraendert() throws Exception {
            LieferantDokument dokument = rechnungMitNummer("RE-001");
            LieferantGeschaeftsdokument gd = dokument.getGeschaeftsdaten();
            gd.setBezahlt(true);
            gd.setBereitsGezahlt(true);

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"dokumentNummer\": \"RE-001\", \"bezahlt\": true}}"))
                    .andExpect(status().isOk());

            assertThat(gd.getBezahlt()).isTrue();
            assertThat(gd.getBereitsGezahlt()).isTrue();
        }

        private LieferantGeschaeftsdokument mitZahlungsangaben() {
            LieferantGeschaeftsdokument gd = rechnungMitNummer("RE-001").getGeschaeftsdaten();
            gd.setZahlungsziel(LocalDate.of(2026, 12, 24));
            gd.setNettoTage(30);
            gd.setSkontoTage(8);
            gd.setSkontoProzent(new BigDecimal("2.00"));
            gd.setZahlungsart("UEBERWEISUNG");
            gd.setBezahltAm(LocalDate.of(2026, 11, 30));
            gd.setTatsaechlichGezahlt(new BigDecimal("116.62"));
            gd.setMitSkonto(true);
            gd.setMwstSatz(new BigDecimal("0.19"));
            return gd;
        }

        @Test
        @DisplayName("zahlungsangabenVollstaendig=true: leere Felder löschen die Zahlungsangaben")
        void vollstaendigeZahlungsangabenLeerenFelder() throws Exception {
            LieferantGeschaeftsdokument gd = mitZahlungsangaben();

            String body = """
                    {"geschaeftsdaten": {
                        "dokumentNummer": "RE-001",
                        "zahlungsangabenVollstaendig": true,
                        "zahlungsziel": "",
                        "nettoTage": null,
                        "skontoTage": null,
                        "skontoProzent": null,
                        "zahlungsart": "",
                        "bezahltAm": null,
                        "tatsaechlichGezahlt": null,
                        "mitSkonto": null,
                        "mwstSatz": null
                    }}
                    """;
            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk());

            assertThat(gd.getZahlungsziel()).isNull();
            assertThat(gd.getNettoTage()).isNull();
            assertThat(gd.getSkontoTage()).isNull();
            assertThat(gd.getSkontoProzent()).isNull();
            assertThat(gd.getZahlungsart()).isNull();
            assertThat(gd.getBezahltAm()).isNull();
            assertThat(gd.getTatsaechlichGezahlt()).isNull();
            assertThat(gd.getMitSkonto()).isFalse();
            // Gemischte Steuersätze: kein einheitlicher Satz
            assertThat(gd.getMwstSatz()).isNull();
        }

        @Test
        @DisplayName("zahlungsangabenVollstaendig=true: gesetzte Werte werden 1:1 übernommen")
        void vollstaendigeZahlungsangabenUebernehmenWerte() throws Exception {
            LieferantGeschaeftsdokument gd = mitZahlungsangaben();

            String body = """
                    {"geschaeftsdaten": {
                        "zahlungsangabenVollstaendig": true,
                        "zahlungsziel": "2027-01-15",
                        "nettoTage": 14,
                        "skontoTage": 7,
                        "skontoProzent": 3.0,
                        "zahlungsart": "SEPA_LASTSCHRIFT",
                        "bezahlt": true,
                        "bezahltAm": "2026-12-01",
                        "tatsaechlichGezahlt": 100.5,
                        "mitSkonto": false,
                        "mwstSatz": 0.07
                    }}
                    """;
            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk());

            assertThat(gd.getZahlungsziel()).isEqualTo(LocalDate.of(2027, 1, 15));
            assertThat(gd.getNettoTage()).isEqualTo(14);
            assertThat(gd.getSkontoTage()).isEqualTo(7);
            assertThat(gd.getSkontoProzent()).isEqualByComparingTo("3.0");
            assertThat(gd.getZahlungsart()).isEqualTo("SEPA_LASTSCHRIFT");
            assertThat(gd.getBezahlt()).isTrue();
            assertThat(gd.getBezahltAm()).isEqualTo(LocalDate.of(2026, 12, 1));
            assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("100.5");
            assertThat(gd.getMitSkonto()).isFalse();
            assertThat(gd.getMwstSatz()).isEqualByComparingTo("0.07");
        }

        @Test
        @DisplayName("zahlungsangabenVollstaendig=true + bezahlt ohne Datum: bezahltAm = heute")
        void vollstaendigBezahltOhneDatumNimmtHeute() throws Exception {
            LieferantGeschaeftsdokument gd = rechnungMitNummer("RE-001").getGeschaeftsdaten();

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"zahlungsangabenVollstaendig\": true, \"bezahlt\": true, \"bezahltAm\": null}}"))
                    .andExpect(status().isOk());

            assertThat(gd.getBezahlt()).isTrue();
            assertThat(gd.getBezahltAm()).isEqualTo(LocalDate.now());
        }

        @Test
        @DisplayName("Ohne zahlungsangabenVollstaendig: null lässt die Zahlungsangaben unverändert")
        void ohneFlagBleibenZahlungsangabenStehen() throws Exception {
            LieferantGeschaeftsdokument gd = mitZahlungsangaben();

            String body = """
                    {"geschaeftsdaten": {
                        "dokumentNummer": "RE-001",
                        "zahlungsziel": "",
                        "nettoTage": null,
                        "skontoTage": null,
                        "skontoProzent": null,
                        "zahlungsart": null,
                        "bezahltAm": "",
                        "tatsaechlichGezahlt": null,
                        "mitSkonto": null,
                        "mwstSatz": null
                    }}
                    """;
            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk());

            assertThat(gd.getZahlungsziel()).isEqualTo(LocalDate.of(2026, 12, 24));
            assertThat(gd.getNettoTage()).isEqualTo(30);
            assertThat(gd.getSkontoTage()).isEqualTo(8);
            assertThat(gd.getSkontoProzent()).isEqualByComparingTo("2.00");
            assertThat(gd.getZahlungsart()).isEqualTo("UEBERWEISUNG");
            assertThat(gd.getBezahltAm()).isEqualTo(LocalDate.of(2026, 11, 30));
            assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("116.62");
            assertThat(gd.getMitSkonto()).isTrue();
            assertThat(gd.getMwstSatz()).isEqualByComparingTo("0.19");
        }

        @ParameterizedTest
        @ValueSource(strings = {"zahlungsziel", "bezahltAm", "dokumentDatum", "liefertermin"})
        @DisplayName("Ungültiges Datum gibt 400 mit deutscher Meldung statt 500")
        void ungueltigesDatumGibt400(String feld) throws Exception {
            rechnungMitNummer("RE-001");

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"" + feld + "\": \"kaputt\", \"zahlungsangabenVollstaendig\": true}}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("kein gültiges Datum")));

            verify(geschaeftsdokumentRepository, never()).save(any());
        }

        @Test
        @DisplayName("Zahlungsart über 50 Zeichen gibt 400")
        void zuLangeZahlungsartGibt400() throws Exception {
            rechnungMitNummer("RE-001");

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"zahlungsart\": \"" + "X".repeat(51) + "\"}}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("höchstens 50 Zeichen")));
        }

        @Test
        @DisplayName("Überlange Eingabe (> 10.000 Zeichen) gibt 400")
        void ueberlangeEingabeGibt400() throws Exception {
            rechnungMitNummer("RE-001");

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"zahlungsangabenVollstaendig\": true, \"dokumentNummer\": \""
                                    + "A".repeat(10_001) + "\"}}"))
                    .andExpect(status().isBadRequest());

            verify(geschaeftsdokumentRepository, never()).save(any());
        }

        @Test
        @DisplayName("XSS- und SQL-Text in der Zahlungsart wird nur als Text gespeichert")
        void xssUndSqlInZahlungsartBleibtText() throws Exception {
            LieferantGeschaeftsdokument gd = rechnungMitNummer("RE-001").getGeschaeftsdaten();

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"zahlungsangabenVollstaendig\": true, "
                                    + "\"zahlungsart\": \"<script>alert(1)</script>\", "
                                    + "\"referenzNummer\": \"'; DROP TABLE x; --\"}}"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));

            assertThat(gd.getZahlungsart()).isEqualTo("<script>alert(1)</script>");
            assertThat(gd.getReferenzNummer()).isEqualTo("'; DROP TABLE x; --");
        }

        @Test
        @DisplayName("Fehler beim Neu-Verknüpfen: Korrektur bleibt gespeichert")
        void relinkFehlerVerwirftKorrekturNicht() throws Exception {
            LieferantDokument dokument = rechnungMitNummer("RE-001");
            doThrow(new IllegalStateException("kaputt")).when(verknuepfung).performRelink(any());

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"geschaeftsdaten\": {\"referenzNummer\": \"90445744/01\"}}"))
                    .andExpect(status().isOk());

            verify(verknuepfung).performRelink(dokument);
        }

        @Test
        @DisplayName("Unbekanntes Dokument gibt 404")
        void unbekanntesDokumentGibt404() throws Exception {
            given(dokumentRepository.findById(999L)).willReturn(Optional.empty());

            mockMvc.perform(put("/api/lieferant-dokumente/999")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"typ\": \"RECHNUNG\"}"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Ohne Lock-Halterung: 409 Conflict")
        void ohneLockGibt409() throws Exception {
            given(dokumentLockService.isHeldBy(any(SperrbarerTyp.class), anyLong(), anyLong())).willReturn(false);

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"typ\": \"RECHNUNG\"}"))
                    .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Lock-Pruefung fragt SperrbarerTyp.EINGANG mit Dokument- und User-ID ab")
        void lockPruefungNutztSperrbarerTypEingang() throws Exception {
            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(1L);
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setId(1L);
            dokument.setGeschaeftsdaten(gd);
            gd.setDokument(dokument);

            given(dokumentRepository.findById(1L)).willReturn(Optional.of(dokument));
            given(geschaeftsdokumentRepository.save(any())).willReturn(gd);
            given(dokumentRepository.save(any())).willReturn(dokument);

            LieferantDokumentDto.Response response = new LieferantDokumentDto.Response();
            response.setId(1L);
            given(dokumentService.getDokumentById(1L)).willReturn(response);

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"typ\": \"RECHNUNG\"}"))
                    .andExpect(status().isOk());

            org.mockito.Mockito.verify(dokumentLockService)
                    .isHeldBy(eq(SperrbarerTyp.EINGANG), eq(1L), eq(42L));
        }

        @Test
        @DisplayName("Ohne Authentication: 401 Unauthorized")
        void ohneAuthGibt401() throws Exception {
            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"typ\": \"RECHNUNG\"}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("SQL Injection in Dokumentnummer wird als String gespeichert")
        void sqlInjectionInDokumentnummer() throws Exception {
            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(1L);
            LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
            gd.setId(1L);
            dokument.setGeschaeftsdaten(gd);
            gd.setDokument(dokument);

            given(dokumentRepository.findById(1L)).willReturn(Optional.of(dokument));
            given(geschaeftsdokumentRepository.save(any())).willReturn(gd);
            given(dokumentRepository.save(any())).willReturn(dokument);

            LieferantDokumentDto.Response response = new LieferantDokumentDto.Response();
            response.setId(1L);
            given(dokumentService.getDokumentById(1L)).willReturn(response);

            String body = """
                    {
                        "geschaeftsdaten": {
                            "dokumentNummer": "'; DROP TABLE lieferant_dokumente; --"
                        }
                    }
                    """;

            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .principal(testAuth())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("XML Content-Type wird abgelehnt")
        void xmlContentTypeWirdAbgelehnt() throws Exception {
            mockMvc.perform(put("/api/lieferant-dokumente/1")
                            .contentType(MediaType.APPLICATION_XML)
                            .content("<dokument />"))
                    .andExpect(status().isUnsupportedMediaType());
        }
    }

    @Nested
    @DisplayName("GET /api/lieferant-dokumente/{dokumentId}")
    class GetDokument {

        @Test
        @DisplayName("Lädt Dokument erfolgreich")
        void laedtDokumentErfolgreich() throws Exception {
            LieferantDokumentDto.Response response = new LieferantDokumentDto.Response();
            response.setId(42L);
            given(dokumentService.getDokumentById(42L)).willReturn(response);

            mockMvc.perform(get("/api/lieferant-dokumente/42"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(42));
        }

        @Test
        @DisplayName("Unbekanntes Dokument gibt 404")
        void unbekanntesDokumentGibt404() throws Exception {
            given(dokumentService.getDokumentById(999L)).willReturn(null);

            mockMvc.perform(get("/api/lieferant-dokumente/999"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("POST /api/lieferant-dokumente/{dokumentId}/reanalyze")
    class ReanalyzeDokument {

        @Test
        @DisplayName("Re-Analyse für unbekanntes Dokument gibt 404")
        void unbekanntesDokumentGibt404() throws Exception {
            given(dokumentRepository.findById(999L)).willReturn(Optional.empty());

            mockMvc.perform(post("/api/lieferant-dokumente/999/reanalyze"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Re-Analyse erfolgreich")
        void reanalyseErfolgreich() throws Exception {
            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(1L);
            given(dokumentRepository.findById(1L)).willReturn(Optional.of(dokument));

            LieferantGeschaeftsdokument result = new LieferantGeschaeftsdokument();
            result.setDokumentNummer("RE-001");
            given(analyseService.analysiereDokument(any())).willReturn(result);

            LieferantDokumentDto.Response response = new LieferantDokumentDto.Response();
            response.setId(1L);
            given(dokumentService.getDokumentById(1L)).willReturn(response);

            mockMvc.perform(post("/api/lieferant-dokumente/1/reanalyze"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1));
        }
    }

    @Nested
    @DisplayName("POST /api/lieferant-dokumente/lieferant/{lieferantId}/reanalyze")
    class ReanalyzeByLieferant {

        @Test
        @DisplayName("Re-Analyse für Lieferant gibt Zusammenfassung")
        void reanalyseByLieferant() throws Exception {
            given(dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(1L)).willReturn(List.of());

            mockMvc.perform(post("/api/lieferant-dokumente/lieferant/1/reanalyze"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lieferantId").value(1))
                    .andExpect(jsonPath("$.gesamt").value(0));
        }
    }

    @Nested
    @DisplayName("POST /api/lieferant-dokumente/relink-all")
    class RelinkAll {

        @Test
        @DisplayName("Relink gibt Ergebnis zurück")
        void relinkAll() throws Exception {
            given(verknuepfung.relinkAlleDokumente()).willReturn(3);

            mockMvc.perform(post("/api/lieferant-dokumente/relink-all"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.neuVerknuepft").value(3));
        }
    }

    @Nested
    @DisplayName("GET /api/lieferant-dokumente/{dokumentId}/download")
    class Download {

        @Test
        @DisplayName("Unbekanntes Dokument gibt 404")
        void unbekanntesDokumentGibt404() throws Exception {
            given(dokumentRepository.findById(999L)).willReturn(Optional.empty());

            mockMvc.perform(get("/api/lieferant-dokumente/999/download"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Dokument ohne Datei gibt 404")
        void dokumentOhneDateiGibt404() throws Exception {
            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(1L);
            // Weder gespeicherterDateiname noch Anhang → die Dateisuche findet nichts
            given(dokumentRepository.findById(1L)).willReturn(Optional.of(dokument));

            mockMvc.perform(get("/api/lieferant-dokumente/1/download"))
                    .andExpect(status().isNotFound());
        }

        /**
         * Happy-Path fuer den Bugfix: Mobile-Belege (vom BelegScanner) werden
         * mit gespeicherterDateiname="belege/<file>" als LieferantDokument
         * promotet. Die Dateisuche muss diese Datei aus
         * <uploadDir>/belege/ ausliefern.
         */
        @Test
        @DisplayName("Mobile-Beleg (gespeicherterDateiname='belege/...') wird aus uploadDir/belege ausgeliefert")
        void mobileBelegWirdAusgeliefert(@TempDir Path workDir) throws Exception {
            Path uploadDir = workDir.resolve("uploads");
            Path belegeDir = uploadDir.resolve("belege");
            Files.createDirectories(belegeDir);
            Files.write(belegeDir.resolve("scan.pdf"), "%PDF-1.4 stub".getBytes());

            dateisucheUnter(uploadDir);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(5L);
            dokument.setOriginalDateiname("scan.pdf");
            dokument.setGespeicherterDateiname("belege/scan.pdf");
            given(dokumentRepository.findById(5L)).willReturn(Optional.of(dokument));

            mockMvc.perform(get("/api/lieferant-dokumente/5/download"))
                    .andExpect(status().isOk());
        }

        /**
         * Defense-in-Depth: ein boesartig gesetzter gespeicherterDateiname mit
         * ../-Traversal darf die Datei NICHT ausserhalb von uploadDir
         * ausliefern. Ohne Containment-Pruefung wuerde
         * `<uploadDir>/../secret.txt` gefunden → LFI. Die Dateisuche verwirft
         * jeden Kandidaten ausserhalb seines Suchordners.
         */
        @Test
        @DisplayName("Path-Traversal in gespeicherterDateiname wird durch Containment-Check blockiert")
        void pathTraversalWirdBlockiert(@TempDir Path workDir) throws Exception {
            // uploadDir ist Subdir, secret.txt liegt als Geschwister im selben
            // workDir → mit "../secret.txt" wuerde eine Suche ohne Haertung den
            // aufgeloesten Pfad treffen.
            Path uploadDir = workDir.resolve("uploads");
            Files.createDirectories(uploadDir);
            Path secret = workDir.resolve("secret.txt");
            Files.writeString(secret, "geheim");

            dateisucheUnter(uploadDir);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(6L);
            dokument.setGespeicherterDateiname("../secret.txt");
            given(dokumentRepository.findById(6L)).willReturn(Optional.of(dokument));

            mockMvc.perform(get("/api/lieferant-dokumente/6/download"))
                    .andExpect(status().isNotFound());
        }

        /**
         * Eine .svg inline und same-origin ausgeliefert waere gespeichertes XSS
         * (SVG darf &lt;script&gt; enthalten). Deshalb ist SVG bewusst nicht auf der
         * Inline-Whitelist: attachment statt inline und octet-stream statt
         * image/svg+xml erzwingen.
         */
        @Test
        @DisplayName("SVG-Datei wird nicht inline, sondern als attachment mit octet-stream ausgeliefert")
        void svgDatei_wirdAlsAttachmentMitOctetStreamAusgeliefert(@TempDir Path workDir) throws Exception {
            Path uploadDir = workDir.resolve("uploads");
            Path belegeDir = uploadDir.resolve("belege");
            Files.createDirectories(belegeDir);
            Files.write(belegeDir.resolve("bild.svg"), "<svg onload=\"alert(1)\"></svg>".getBytes());

            dateisucheUnter(uploadDir);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(7L);
            dokument.setOriginalDateiname("bild.svg");
            dokument.setGespeicherterDateiname("belege/bild.svg");
            given(dokumentRepository.findById(7L)).willReturn(Optional.of(dokument));

            mockMvc.perform(get("/api/lieferant-dokumente/7/download"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/octet-stream"))
                    .andExpect(header().stringValues("Content-Disposition",
                            org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.startsWith("attachment;"))))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        }

        @Test
        @DisplayName("PDF-Datei wird inline mit application/pdf ausgeliefert, inkl. nosniff-Header")
        void pdfDatei_wirdInlineMitApplicationPdfAusgeliefert(@TempDir Path workDir) throws Exception {
            Path uploadDir = workDir.resolve("uploads");
            Path belegeDir = uploadDir.resolve("belege");
            Files.createDirectories(belegeDir);
            Files.write(belegeDir.resolve("rechnung.pdf"), "%PDF-1.4 stub".getBytes());

            dateisucheUnter(uploadDir);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(8L);
            dokument.setOriginalDateiname("rechnung.pdf");
            dokument.setGespeicherterDateiname("belege/rechnung.pdf");
            given(dokumentRepository.findById(8L)).willReturn(Optional.of(dokument));

            mockMvc.perform(get("/api/lieferant-dokumente/8/download"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/pdf"))
                    .andExpect(header().stringValues("Content-Disposition",
                            org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.startsWith("inline;"))))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        }

        /**
         * Der MIME-Typ kommt aus den eigenen Daten, nicht aus
         * {@code Files.probeContentType}: Das fragt unter Windows die Registry und
         * unter Linux /etc/mime.types und liefert null, wenn dort nichts steht -
         * dann faellt jedes PDF aus der Whitelist und die Vorschau bricht weg, je
         * nach Maschine. Hier traegt der Anhang den Typ, der Dateiname gaebe nichts
         * her.
         */
        @Test
        @DisplayName("MIME-Typ des E-Mail-Anhangs entscheidet, auch ohne Dateiendung")
        void mimeTypAusDemAnhang_entscheidetUeberInline(@TempDir Path workDir) throws Exception {
            Path uploadDir = workDir.resolve("uploads");
            Path belegeDir = uploadDir.resolve("belege");
            Files.createDirectories(belegeDir);
            Files.write(belegeDir.resolve("anhang.dat"), "%PDF-1.4 stub".getBytes());

            dateisucheUnter(uploadDir);

            EmailAttachment anhang = new EmailAttachment();
            anhang.setOriginalFilename("Rechnung Mai");
            anhang.setStoredFilename("belege/anhang.dat");
            anhang.setMimeType("application/pdf");

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(10L);
            dokument.setAttachment(anhang);
            given(dokumentRepository.findById(10L)).willReturn(Optional.of(dokument));

            mockMvc.perform(get("/api/lieferant-dokumente/10/download"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/pdf"))
                    .andExpect(header().stringValues("Content-Disposition",
                            org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.startsWith("inline;"))));
        }

        /**
         * Der Typ am Anhang stammt aus einer fremden E-Mail. Er muss dieselbe
         * Whitelist passieren wie ein aus der Endung abgeleiteter Typ.
         */
        @Test
        @DisplayName("SVG-Typ am E-Mail-Anhang wird ebenfalls als attachment ausgeliefert")
        void svgTypAmAnhang_wirdAlsAttachmentAusgeliefert(@TempDir Path workDir) throws Exception {
            Path uploadDir = workDir.resolve("uploads");
            Path belegeDir = uploadDir.resolve("belege");
            Files.createDirectories(belegeDir);
            Files.write(belegeDir.resolve("anhang2.dat"), "<svg onload=\"alert(1)\"></svg>".getBytes());

            dateisucheUnter(uploadDir);

            EmailAttachment anhang = new EmailAttachment();
            anhang.setOriginalFilename("logo.svg");
            anhang.setStoredFilename("belege/anhang2.dat");
            anhang.setMimeType("image/svg+xml");

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(11L);
            dokument.setAttachment(anhang);
            given(dokumentRepository.findById(11L)).willReturn(Optional.of(dokument));

            mockMvc.perform(get("/api/lieferant-dokumente/11/download"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "application/octet-stream"))
                    .andExpect(header().stringValues("Content-Disposition",
                            org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.startsWith("attachment;"))))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        }

        /**
         * Frueher wurde der Content-Disposition-Header per String-Konkatenation
         * gebaut ("inline; filename=\"" + filename + "\""). Ein Anfuehrungszeichen
         * im Dateinamen konnte so aus dem filename-Attribut ausbrechen und ein
         * zusaetzliches Header-Attribut einschleusen. Der ContentDisposition-Builder
         * kodiert stattdessen RFC-5987-konform ueber filename*=.
         */
        @Test
        @DisplayName("Dateiname mit Anfuehrungszeichen bricht nicht aus dem filename-Attribut aus")
        void dateinameMitAnfuehrungszeichen_kannNichtAusbrechen(@TempDir Path workDir) throws Exception {
            Path uploadDir = workDir.resolve("uploads");
            Path belegeDir = uploadDir.resolve("belege");
            Files.createDirectories(belegeDir);
            Files.write(belegeDir.resolve("scan.pdf"), "%PDF-1.4 stub".getBytes());

            dateisucheUnter(uploadDir);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
            dokument.setId(9L);
            dokument.setOriginalDateiname("a\";x=\"b.pdf");
            dokument.setGespeicherterDateiname("belege/scan.pdf");
            given(dokumentRepository.findById(9L)).willReturn(Optional.of(dokument));

            // Tatsaechliches Verhalten von ContentDisposition.builder() lokal verifiziert
            // (nicht geraten) - identisch zum Befund in ArtikelDokumenteControllerTest.
            mockMvc.perform(get("/api/lieferant-dokumente/9/download"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition",
                            "inline; filename=\"a\\\";x=\\\"b.pdf\"; filename*=UTF-8''a%22%3Bx%3D%22b.pdf"));
        }
    }

    @Nested
    @DisplayName("POST /api/lieferant-dokumente/process-email/{emailId}")
    class ProcessEmail {

        @Test
        @DisplayName("Unbekannte Email gibt 404")
        void unbekannteEmailGibt404() throws Exception {
            given(emailRepository.findById(999L)).willReturn(Optional.empty());

            mockMvc.perform(post("/api/lieferant-dokumente/process-email/999"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("DELETE /api/lieferant-dokumente/{id}")
    class LoescheDokument {

        @Test
        @DisplayName("Löscht Dokument erfolgreich → 204")
        void loeschtErfolgreich_gibt204() throws Exception {
            doNothing().when(dokumentService).loescheDokument(eq(1L), anyString());

            mockMvc.perform(delete("/api/lieferant-dokumente/1").principal(testAuth()))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Unbekannte ID → 404")
        void unbekannteId_gibt404() throws Exception {
            doThrow(new EntityNotFoundException("Dokument nicht gefunden: 99"))
                    .when(dokumentService).loescheDokument(eq(99L), anyString());

            mockMvc.perform(delete("/api/lieferant-dokumente/99").principal(testAuth()))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("GoBD-geschützter Typ (RECHNUNG) → 422 mit Fehlermeldung")
        void goBDGeschuetzterTyp_gibt422() throws Exception {
            doThrow(new IllegalArgumentException("GoBD-Aufbewahrungspflicht"))
                    .when(dokumentService).loescheDokument(eq(2L), anyString());

            mockMvc.perform(delete("/api/lieferant-dokumente/2").principal(testAuth()))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.message").value("GoBD-Aufbewahrungspflicht"));
        }
    }
}
