package org.example.kalkulationsprogramm.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

import tools.jackson.databind.ObjectMapper;

@WebMvcTest(OffenePostenController.class)
@AutoConfigureMockMvc(addFilters = false)
@org.springframework.context.annotation.Import(org.example.kalkulationsprogramm.testsupport.OffenePostenBausteine.class)
@MockitoBean(types = org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository.class)
class OffenePostenControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;

        @MockitoBean org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.FrontendUserProfileService frontendUserProfileService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentVorschau dokumentVorschau;

    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ProjektRepository projektRepository;

    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ProjektDokumentRepository projektDokumentRepository;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.DateiSpeicherService dateiSpeicherService;

    @MockitoBean
    private org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService projektpreisService;

    @MockitoBean
    private LieferantDokumentZugriffService zugriffService;

    @BeforeEach
    void alleTypenSichtbar() {
        // Die Typ-Rechte selbst prüfen die Tests unten ("Dokumentrechte") und LieferantDokumentZugriffServiceTest.
        given(zugriffService.sichtbareTypen(any(), any()))
                .willReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
    }

    private Mitarbeiter buildMitarbeiter(boolean darfGenehmigen, boolean darfSehen) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(1L);
        Abteilung abt = new Abteilung();
        abt.setId(1L);
        abt.setDarfRechnungenGenehmigen(darfGenehmigen);
        abt.setDarfRechnungenSehen(darfSehen);
        Set<Abteilung> abteilungen = new HashSet<>();
        abteilungen.add(abt);
        m.setAbteilungen(abteilungen);
        return m;
    }

    private LieferantDokument dokument(Long id, LieferantDokumentTyp typ) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setTyp(typ);
        return dokument;
    }

    private LieferantGeschaeftsdokument buildGeschaeftsdokument(Long id) {
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(id);
        gd.setDokumentNummer("RE-001");
        gd.setDokumentDatum(LocalDate.of(2024, 1, 15));
        gd.setBetragBrutto(new BigDecimal("1190.00"));
        gd.setBetragNetto(new BigDecimal("1000.00"));
        gd.setBezahlt(false);
        gd.setGenehmigt(false);
        gd.setDokument(dokument(id, LieferantDokumentTyp.RECHNUNG));
        return gd;
    }

    @Nested
    @DisplayName("GET /api/offene-posten/eingang")
    class OffeneEingangsrechnungen {

        @Test
        @DisplayName("Abteilung Büro (3) sieht alle offenen Rechnungen")
        void bueroSiehtAlleRechnungen() throws Exception {
            Mitarbeiter m = buildMitarbeiter(true, true);
            given(anmeldeCodes.findeAktiven("buero-token")).willReturn(Optional.of(m));

            LieferantGeschaeftsdokument gd = buildGeschaeftsdokument(1L);
            given(geschaeftsdokumentRepository.findAllOffeneEingangsrechnungen()).willReturn(List.of(gd));

            mockMvc.perform(get("/api/offene-posten/eingang")
                            .header("X-Auth-Token", "buero-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].dokumentNummer").value("RE-001"))
                    .andExpect(jsonPath("$[0].darfGenehmigen").value(true));
        }

        @Test
        @DisplayName("Abteilung Buchhaltung (2) sieht nur genehmigte Rechnungen")
        void buchhaltungSiehtNurGenehmigte() throws Exception {
            Mitarbeiter m = buildMitarbeiter(false, true);
            given(anmeldeCodes.findeAktiven("bh-token")).willReturn(Optional.of(m));
            given(geschaeftsdokumentRepository.findAllOffeneGenehmigte()).willReturn(List.of());

            mockMvc.perform(get("/api/offene-posten/eingang")
                            .header("X-Auth-Token", "bh-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isArray())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("Ohne Token bekommt leere Liste")
        void ohneTokenLeereListe() throws Exception {
            mockMvc.perform(get("/api/offene-posten/eingang"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("Ungültiger Token bekommt leere Liste")
        void ungueltigerTokenLeereListe() throws Exception {
            given(anmeldeCodes.findeAktiven("invalid")).willReturn(Optional.empty());

            mockMvc.perform(get("/api/offene-posten/eingang")
                            .header("X-Auth-Token", "invalid"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("E-Rechnung: Link zur Original-XML und Lesefassung-Kennzeichen wie auf der Belegkarte")
        void eRechnungLiefertXmlLinkUndLesefassung() throws Exception {
            Mitarbeiter m = buildMitarbeiter(true, true);
            given(anmeldeCodes.findeAktiven("buero-token")).willReturn(Optional.of(m));

            Lieferanten lieferant = new Lieferanten();
            lieferant.setId(7L);
            LieferantGeschaeftsdokument eRechnung = buildGeschaeftsdokument(1L);
            eRechnung.getDokument().setLieferant(lieferant);
            eRechnung.getDokument().setOriginalXmlDateiname("abc_rechnung.xml");
            eRechnung.getDokument().setLesefassung(true);
            LieferantGeschaeftsdokument pdfRechnung = buildGeschaeftsdokument(2L);
            pdfRechnung.getDokument().setLieferant(lieferant);
            given(geschaeftsdokumentRepository.findAllOffeneEingangsrechnungen())
                    .willReturn(List.of(eRechnung, pdfRechnung));

            mockMvc.perform(get("/api/offene-posten/eingang")
                            .header("X-Auth-Token", "buero-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].originalXmlUrl").value("/api/lieferanten/7/dokumente/1/original-xml"))
                    .andExpect(jsonPath("$[0].lesefassung").value(true))
                    .andExpect(jsonPath("$[1].originalXmlUrl").doesNotExist())
                    .andExpect(jsonPath("$[1].lesefassung").value(false));
        }

        @Test
        @DisplayName("Prüfhinweise: fehlendes Zahlungsziel wird genannt, vollständige Rechnung hat eine leere Liste")
        void fehlendeAngaben() throws Exception {
            Mitarbeiter m = buildMitarbeiter(true, true);
            given(anmeldeCodes.findeAktiven("buero-token")).willReturn(Optional.of(m));
            LieferantGeschaeftsdokument ohneZiel = buildGeschaeftsdokument(1L);
            LieferantGeschaeftsdokument vollstaendig = buildGeschaeftsdokument(2L);
            vollstaendig.setZahlungsziel(LocalDate.of(2024, 2, 14));
            given(geschaeftsdokumentRepository.findAllOffeneEingangsrechnungen())
                    .willReturn(List.of(ohneZiel, vollstaendig));

            mockMvc.perform(get("/api/offene-posten/eingang")
                            .header("X-Auth-Token", "buero-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].fehlendeAngaben[0]").value("Zahlungsziel fehlt"))
                    .andExpect(jsonPath("$[0].fehlendeAngaben.length()").value(1))
                    .andExpect(jsonPath("$[1].fehlendeAngaben").isArray())
                    .andExpect(jsonPath("$[1].fehlendeAngaben").isEmpty());
        }
    }

    @Nested
    @DisplayName("GET /api/offene-posten/eingang/alle")
    class AlleEingangsrechnungen {

        @Test
        @DisplayName("Abteilung Büro sieht alle Rechnungen")
        void bueroSiehtAlleRechnungen() throws Exception {
            Mitarbeiter m = buildMitarbeiter(true, true);
            given(anmeldeCodes.findeAktiven("buero-token")).willReturn(Optional.of(m));
            given(geschaeftsdokumentRepository.findAllEingangsrechnungen()).willReturn(List.of());

            mockMvc.perform(get("/api/offene-posten/eingang/alle")
                            .header("X-Auth-Token", "buero-token"))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("PUT /api/offene-posten/eingang/{id}/bezahlt")
    class Bezahlt {

        @Test
        @DisplayName("Setzt Rechnung als bezahlt")
        void setztAlsBezahlt() throws Exception {
            Mitarbeiter m = buildMitarbeiter(true, true);
            given(anmeldeCodes.findeAktiven("token")).willReturn(Optional.of(m));

            LieferantGeschaeftsdokument gd = buildGeschaeftsdokument(1L);
            given(geschaeftsdokumentRepository.findById(1L)).willReturn(Optional.of(gd));
            given(geschaeftsdokumentRepository.save(any())).willReturn(gd);

            mockMvc.perform(put("/api/offene-posten/eingang/1/bezahlt")
                            .header("X-Auth-Token", "token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bezahlt\": true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1));
        }

        @Test
        @DisplayName("Haken raus setzt auch das automatisch erkannte 'bereits gezahlt' zurück")
        void hakenRausSetztBeideFlagsZurueck() throws Exception {
            given(anmeldeCodes.findeAktiven("token")).willReturn(Optional.of(buildMitarbeiter(true, true)));
            LieferantGeschaeftsdokument gd = buildGeschaeftsdokument(1L);
            gd.setBezahlt(true);
            gd.setBereitsGezahlt(true);
            gd.setBezahltAm(LocalDate.of(2024, 1, 15));
            given(geschaeftsdokumentRepository.findById(1L)).willReturn(Optional.of(gd));
            given(geschaeftsdokumentRepository.save(any())).willReturn(gd);

            mockMvc.perform(put("/api/offene-posten/eingang/1/bezahlt")
                            .header("X-Auth-Token", "token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bezahlt\": false}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.bezahlt").value(false))
                    .andExpect(jsonPath("$.bereitsGezahlt").value(false));

            assertThat(gd.getBezahlt()).isFalse();
            assertThat(gd.getBereitsGezahlt()).isFalse();
            assertThat(gd.getBezahltAm()).isNull();
        }

        @Test
        @DisplayName("Unbekannte Rechnung gibt 404")
        void unbekannteRechnungGibt404() throws Exception {
            given(geschaeftsdokumentRepository.findById(999L)).willReturn(Optional.empty());

            mockMvc.perform(put("/api/offene-posten/eingang/999/bezahlt")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bezahlt\": true}"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Skonto wird berechnet wenn innerhalb Frist")
        void skontoBerechnung() throws Exception {
            Mitarbeiter m = buildMitarbeiter(true, true);
            given(anmeldeCodes.findeAktiven("token")).willReturn(Optional.of(m));

            LieferantGeschaeftsdokument gd = buildGeschaeftsdokument(1L);
            gd.setSkontoTage(30);
            gd.setSkontoProzent(new BigDecimal("2.00"));
            gd.setDokumentDatum(LocalDate.now().minusDays(5)); // innerhalb Skonto-Frist
            given(geschaeftsdokumentRepository.findById(1L)).willReturn(Optional.of(gd));
            given(geschaeftsdokumentRepository.save(any())).willReturn(gd);

            mockMvc.perform(put("/api/offene-posten/eingang/1/bezahlt")
                            .header("X-Auth-Token", "token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bezahlt\": true}"))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("PATCH /api/offene-posten/eingang/{id}/genehmigen")
    class Genehmigen {

        @Test
        @DisplayName("Büro-Mitarbeiter kann genehmigen")
        void bueroKannGenehmigen() throws Exception {
            Mitarbeiter m = buildMitarbeiter(true, true);
            given(anmeldeCodes.findeAktiven("buero-token")).willReturn(Optional.of(m));

            LieferantGeschaeftsdokument gd = buildGeschaeftsdokument(1L);
            given(geschaeftsdokumentRepository.findById(1L)).willReturn(Optional.of(gd));
            given(geschaeftsdokumentRepository.save(any())).willReturn(gd);

            mockMvc.perform(patch("/api/offene-posten/eingang/1/genehmigen")
                            .header("X-Auth-Token", "buero-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"genehmigt\": true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.genehmigt").value(true));
        }

        @Test
        @DisplayName("Buchhaltung (Abt. 2) darf nicht genehmigen → 403")
        void buchhaltungDarfNichtGenehmigen() throws Exception {
            Mitarbeiter m = buildMitarbeiter(false, true);
            given(anmeldeCodes.findeAktiven("bh-token")).willReturn(Optional.of(m));

            mockMvc.perform(patch("/api/offene-posten/eingang/1/genehmigen")
                            .header("X-Auth-Token", "bh-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"genehmigt\": true}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Ohne Token darf nicht genehmigen → 403")
        void ohneTokenDarfNichtGenehmigen() throws Exception {
            mockMvc.perform(patch("/api/offene-posten/eingang/1/genehmigen")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"genehmigt\": true}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Unbekannte Rechnung gibt 404 (bei berechtigtem Benutzer)")
        void unbekannteRechnungGibt404() throws Exception {
            Mitarbeiter m = buildMitarbeiter(true, true);
            given(anmeldeCodes.findeAktiven("buero-token")).willReturn(Optional.of(m));
            given(geschaeftsdokumentRepository.findById(999L)).willReturn(Optional.empty());

            mockMvc.perform(patch("/api/offene-posten/eingang/999/genehmigen")
                            .header("X-Auth-Token", "buero-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"genehmigt\": true}"))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("SQL Injection im Token wird nicht interpretiert")
        void sqlInjectionImToken() throws Exception {
            String sqlToken = "'; DROP TABLE mitarbeiter; --";
            given(anmeldeCodes.findeAktiven(sqlToken)).willReturn(Optional.empty());

            mockMvc.perform(patch("/api/offene-posten/eingang/1/genehmigen")
                            .header("X-Auth-Token", sqlToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"genehmigt\": true}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("Dokumentrechte (Typ-Prüfung)")
    class Dokumentrechte {

        @Test
        @DisplayName("Offene Posten zeigen nur Dokumenttypen, die der Aufrufer sehen darf")
        void listeEnthaeltNurSichtbareTypen() throws Exception {
            given(zugriffService.sichtbareTypen(any(), any()))
                    .willReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.RECHNUNG)));
            given(anmeldeCodes.findeAktiven("buero-token"))
                    .willReturn(Optional.of(buildMitarbeiter(true, true)));
            LieferantGeschaeftsdokument rechnung = buildGeschaeftsdokument(1L);
            LieferantGeschaeftsdokument gutschrift = buildGeschaeftsdokument(2L);
            gutschrift.setDokument(dokument(2L, LieferantDokumentTyp.GUTSCHRIFT));
            gutschrift.setDokumentNummer("GU-001");
            LieferantGeschaeftsdokument ohneDokument = buildGeschaeftsdokument(3L);
            ohneDokument.setDokument(null);
            given(geschaeftsdokumentRepository.findAllOffeneEingangsrechnungen())
                    .willReturn(List.of(rechnung, gutschrift, ohneDokument));

            mockMvc.perform(get("/api/offene-posten/eingang").header("X-Auth-Token", "buero-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].dokumentNummer").value("RE-001"));
        }

        @Test
        @DisplayName("Alle Eingangsrechnungen: ohne Rechnungs-Recht bleibt die Liste leer")
        void alleListeOhneRechnungsRechtIstLeer() throws Exception {
            given(zugriffService.sichtbareTypen(any(), any()))
                    .willReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN)));
            given(anmeldeCodes.findeAktiven("buero-token"))
                    .willReturn(Optional.of(buildMitarbeiter(true, true)));
            given(geschaeftsdokumentRepository.findAllEingangsrechnungen())
                    .willReturn(List.of(buildGeschaeftsdokument(1L)));

            mockMvc.perform(get("/api/offene-posten/eingang/alle").header("X-Auth-Token", "buero-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("Nicht angemeldeter Aufrufer sieht keinen Typ")
        void nichtAngemeldetSiehtNichts() throws Exception {
            given(zugriffService.sichtbareTypen(any(), any())).willReturn(Optional.empty());
            given(anmeldeCodes.findeAktiven("buero-token"))
                    .willReturn(Optional.of(buildMitarbeiter(true, true)));
            given(geschaeftsdokumentRepository.findAllOffeneEingangsrechnungen())
                    .willReturn(List.of(buildGeschaeftsdokument(1L)));

            mockMvc.perform(get("/api/offene-posten/eingang").header("X-Auth-Token", "buero-token"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("Bezahlt/Genehmigt auf ein nicht sichtbares Dokument: 404, nichts wird gespeichert")
        void schreibenAufNichtSichtbaresDokumentGibt404() throws Exception {
            given(zugriffService.sichtbareTypen(any(), any()))
                    .willReturn(Optional.of(EnumSet.of(LieferantDokumentTyp.LIEFERSCHEIN)));
            given(anmeldeCodes.findeAktiven("buero-token"))
                    .willReturn(Optional.of(buildMitarbeiter(true, true)));
            given(geschaeftsdokumentRepository.findById(1L)).willReturn(Optional.of(buildGeschaeftsdokument(1L)));

            mockMvc.perform(put("/api/offene-posten/eingang/1/bezahlt")
                            .header("X-Auth-Token", "buero-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"bezahlt\": true}"))
                    .andExpect(status().isNotFound());
            mockMvc.perform(patch("/api/offene-posten/eingang/1/genehmigen")
                            .header("X-Auth-Token", "buero-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"genehmigt\": true}"))
                    .andExpect(status().isNotFound());

            org.mockito.Mockito.verify(geschaeftsdokumentRepository, org.mockito.Mockito.never()).save(any());
        }
    }

    @Nested
    @DisplayName("Ausgangsrechnung manuell erfassen")
    class ImportAusgangsrechnung {

        private org.springframework.mock.web.MockMultipartFile pdf() {
            return new org.springframework.mock.web.MockMultipartFile(
                    "datei", "rechnung.pdf", MediaType.APPLICATION_PDF_VALUE, "inhalt".getBytes());
        }

        @Test
        @DisplayName("Übernimmt Betrag und stößt die Preisberechnung an")
        void importiertRechnungUndBerechnetProjektpreisNeu() throws Exception {
            org.example.kalkulationsprogramm.domain.Projekt projekt =
                    new org.example.kalkulationsprogramm.domain.Projekt();
            projekt.setId(5L);
            projekt.setBauvorhaben("Carport Musterstraße");

            org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument gespeichert =
                    new org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument();
            gespeichert.setId(77L);

            given(projektRepository.findById(5L)).willReturn(Optional.of(projekt));
            given(projektDokumentRepository.existsRechnungsnummer(
                    org.example.kalkulationsprogramm.util.Rechnungsnummern.schreibweisen("RE-2026-100"))).willReturn(false);
            given(dateiSpeicherService.speichereDatei(any(), any(), any())).willReturn(gespeichert);
            given(projektDokumentRepository.save(any())).willReturn(gespeichert);

            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/offene-posten/ausgang/import")
                            .file(pdf())
                            .param("projektId", "5")
                            .param("rechnungsnummer", "RE-2026-100")
                            .param("betragBrutto", "1190.00"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rechnungsnummer").value("RE-2026-100"));

            org.mockito.Mockito.verify(projektpreisService)
                    .aktualisiereProjektPreisAusDokumenten(5L);
        }

        @Test
        @DisplayName("Ohne Betrag: 400, damit der Auftragspreis nicht verloren geht")
        void lehntRechnungOhneBetragAb() throws Exception {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/offene-posten/ausgang/import")
                            .file(pdf())
                            .param("projektId", "5")
                            .param("rechnungsnummer", "RE-2026-101"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("Rechnungsbetrag ist erforderlich"));

            org.mockito.Mockito.verifyNoInteractions(projektpreisService);
        }

        @Test
        @DisplayName("Betrag 0 oder negativ wird abgelehnt")
        void lehntNichtPositivenBetragAb() throws Exception {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/offene-posten/ausgang/import")
                            .file(pdf())
                            .param("projektId", "5")
                            .param("rechnungsnummer", "RE-2026-102")
                            .param("betragBrutto", "0"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("Rechnungsbetrag muss größer als 0 sein"));
        }

        @Test
        @DisplayName("Betrag ohne Zahlenformat wird abgefangen statt zu crashen")
        void lehntUngueltigenBetragAb() throws Exception {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/offene-posten/ausgang/import")
                            .file(pdf())
                            .param("projektId", "5")
                            .param("rechnungsnummer", "RE-2026-103")
                            .param("betragBrutto", "<script>alert(1)</script>"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("Rechnungsbetrag ist keine gültige Zahl"));
        }

        @Test
        @DisplayName("Unbekanntes Projekt wird abgelehnt")
        void lehntUnbekanntesProjektAb() throws Exception {
            given(projektRepository.findById(Long.MAX_VALUE)).willReturn(Optional.empty());

            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/offene-posten/ausgang/import")
                            .file(pdf())
                            .param("projektId", String.valueOf(Long.MAX_VALUE))
                            .param("rechnungsnummer", "RE-2026-104")
                            .param("betragBrutto", "500.00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("Projekt nicht gefunden"));

            org.mockito.Mockito.verifyNoInteractions(projektpreisService);
        }

        @Test
        @DisplayName("Doppelte Rechnungsnummer wird abgelehnt")
        void lehntDoppelteRechnungsnummerAb() throws Exception {
            org.example.kalkulationsprogramm.domain.Projekt projekt =
                    new org.example.kalkulationsprogramm.domain.Projekt();
            projekt.setId(5L);

            given(projektRepository.findById(5L)).willReturn(Optional.of(projekt));
            given(projektDokumentRepository.existsRechnungsnummer(
                    org.example.kalkulationsprogramm.util.Rechnungsnummern.schreibweisen("RE-2026-100"))).willReturn(true);

            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/offene-posten/ausgang/import")
                            .file(pdf())
                            .param("projektId", "5")
                            .param("rechnungsnummer", "RE-2026-100")
                            .param("betragBrutto", "500.00"))
                    .andExpect(status().isConflict());

            org.mockito.Mockito.verifyNoInteractions(projektpreisService);
        }

        @Test
        @DisplayName("Nummer ohne RE- wird abgelehnt, wenn sie mit RE- schon erfasst ist (Issue #503)")
        void lehntNummerOhneKuerzelAbWennSieMitKuerzelSchonErfasstIst() throws Exception {
            org.example.kalkulationsprogramm.domain.Projekt projekt =
                    new org.example.kalkulationsprogramm.domain.Projekt();
            projekt.setId(5L);
            given(projektRepository.findById(5L)).willReturn(Optional.of(projekt));
            given(projektDokumentRepository.existsRechnungsnummer(
                    org.example.kalkulationsprogramm.util.Rechnungsnummern.schreibweisen("2025/03/00012")))
                    .willReturn(true);

            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .multipart("/api/offene-posten/ausgang/import")
                            .file(pdf())
                            .param("projektId", "5")
                            .param("rechnungsnummer", "2025/03/00012")
                            .param("betragBrutto", "1190.00"))
                    .andExpect(status().isConflict());

            org.mockito.Mockito.verify(dateiSpeicherService, org.mockito.Mockito.never())
                    .speichereDatei(any(), any(), any());
        }
    }
}
