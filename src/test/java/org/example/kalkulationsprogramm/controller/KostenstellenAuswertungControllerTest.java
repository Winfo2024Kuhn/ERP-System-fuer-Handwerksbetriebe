package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstelleAuswertungDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstelleKennzahlenDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungDto;
import org.example.kalkulationsprogramm.dto.kostenstellen.KostenstellenBuchungenSeiteDto;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Quelle;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sicht;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sortierung;
import org.example.kalkulationsprogramm.service.kostenstellen.KostenstellenAuswertungService;
import org.example.kalkulationsprogramm.service.kostenstellen.KostenstellenBuchungsAnfrage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/**
 * Detailseite einer Kostenstelle über HTTP: Anmeldung, Eingabeprüfung mit Meldungen, Weitergabe
 * der Sicht (Rechte) und die Form der Antworten. Fachlogik: {@code KostenstellenAuswertungServiceTest},
 * Abfragen: {@code KostenstellenBuchungRepositoryTest}.
 */
@WebMvcTest(controllers = KostenstellenAuswertungController.class)
@Import({ SecurityConfig.class, KostenstellenAuswertungControllerTest.EchteFilterBeans.class })
class KostenstellenAuswertungControllerTest {

    @org.springframework.boot.test.context.TestConfiguration
    static class EchteFilterBeans {
        @org.springframework.context.annotation.Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String BASIS = "/api/kostenstellen-auswertung";
    private static final String ALT = "/api/bestellungen-uebersicht/kostenstellen/auswertung";
    private static final Sicht SICHT = new Sicht(EnumSet.of(LieferantDokumentTyp.RECHNUNG), false);

    @Autowired private MockMvc mockMvc;

    @MockitoBean private KostenstellenAuswertungService service;
    @MockitoBean private FrontendUserDetailsService frontendUserDetailsService;

    @BeforeEach
    void angemeldetMitSicht() {
        given(service.sicht(any(), any())).willReturn(Optional.of(SICHT));
    }

    private static KostenstellenBuchungenSeiteDto leereSeite() {
        return new KostenstellenBuchungenSeiteDto(List.of(), 0, BigDecimal.ZERO, 0, 25, null);
    }

    // ---------- Anmeldung ----------

    @Test
    @DisplayName("Ohne Anmeldung: 401 auf allen Pfaden")
    void ohneAnmeldung() throws Exception {
        for (String pfad : List.of(BASIS + "/12/kennzahlen?jahr=2026", BASIS + "/12/buchungen",
                BASIS + "/12/buchungen/export", ALT + "?jahr=2026")) {
            mockMvc.perform(get(pfad)).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser
    @DisplayName("Angemeldet, aber ohne zuordenbare Rechte (Sicht leer): 401, nichts wird geladen")
    void ohneSicht() throws Exception {
        given(service.sicht(any(), any())).willReturn(Optional.empty());

        for (String pfad : List.of(BASIS + "/12/kennzahlen?jahr=2026", BASIS + "/12/buchungen",
                BASIS + "/12/buchungen/export", ALT + "?jahr=2026")) {
            mockMvc.perform(get(pfad)).andExpect(status().isUnauthorized());
        }
        verify(service, org.mockito.Mockito.times(4)).sicht(any(), any());
        verifyNoMoreInteractions(service);
    }

    @Test
    @WithMockUser
    @DisplayName("Kein Admin-Zwang; nur lesend: POST gibt es nicht")
    void nurLesend() throws Exception {
        given(service.buchungen(anyLong(), any(), any())).willReturn(leereSeite());

        mockMvc.perform(get(BASIS + "/12/buchungen")).andExpect(status().isOk());
        mockMvc.perform(post(BASIS + "/12/buchungen")).andExpect(status().isForbidden()); // ohne CSRF
        mockMvc.perform(post(BASIS + "/12/buchungen").with(csrf())).andExpect(status().isMethodNotAllowed());
    }

    // ---------- Kennzahlen ----------

    @Test
    @WithMockUser
    @DisplayName("Kennzahlen: Antwort wie im Vertrag, Sicht des Aufrufers wird weitergegeben")
    void kennzahlen() throws Exception {
        given(service.kennzahlen(12L, new KostenstellenBuchungsAnfrage.Zeitraum(2026, 3), SICHT)).willReturn(
                new KostenstelleKennzahlenDto(
                        new KostenstelleKennzahlenDto.Kostenstelle(12L, "Fuhrpark", "GEMEINKOSTEN", "Autos", true),
                        2026, 3, new BigDecimal("1234.50"), new BigDecimal("980.00"), 14L, 2,
                        List.of(new KostenstelleKennzahlenDto.Monat(1, new BigDecimal("100.00"),
                                new BigDecimal("80.00"))),
                        List.of(new KostenstelleKennzahlenDto.Lieferant(5L, "Muster GmbH", new BigDecimal("800.00"),
                                6), new KostenstelleKennzahlenDto.Lieferant(null, null, BigDecimal.ONE, 1))));

        mockMvc.perform(get(BASIS + "/12/kennzahlen").param("jahr", "2026").param("monat", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kostenstelle.id").value(12))
                .andExpect(jsonPath("$.kostenstelle.bezeichnung").value("Fuhrpark"))
                .andExpect(jsonPath("$.kostenstelle.typ").value("GEMEINKOSTEN"))
                .andExpect(jsonPath("$.kostenstelle.beschreibung").value("Autos"))
                .andExpect(jsonPath("$.kostenstelle.aktiv").value(true))
                .andExpect(jsonPath("$.jahr").value(2026))
                .andExpect(jsonPath("$.monat").value(3))
                .andExpect(jsonPath("$.summe").value(1234.50))
                .andExpect(jsonPath("$.summeVorjahr").value(980.00))
                .andExpect(jsonPath("$.anzahl").value(14))
                .andExpect(jsonPath("$.anzahlOhneDatum").value(2))
                .andExpect(jsonPath("$.monate[0].monat").value(1))
                .andExpect(jsonPath("$.monate[0].summe").value(100.00))
                .andExpect(jsonPath("$.monate[0].summeVorjahr").value(80.00))
                .andExpect(jsonPath("$.lieferanten[0].lieferantId").value(5))
                .andExpect(jsonPath("$.lieferanten[0].name").value("Muster GmbH"))
                .andExpect(jsonPath("$.lieferanten[0].summe").value(800.00))
                .andExpect(jsonPath("$.lieferanten[0].anzahl").value(6))
                .andExpect(jsonPath("$.lieferanten[1].lieferantId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.lieferanten[1].name").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    @WithMockUser
    @DisplayName("Kennzahlen ohne Jahr: Felder sind null bzw. leere Listen, nicht weggelassen")
    void kennzahlenOhneJahr() throws Exception {
        given(service.kennzahlen(12L, new KostenstellenBuchungsAnfrage.Zeitraum(null, null), SICHT)).willReturn(
                new KostenstelleKennzahlenDto(
                        new KostenstelleKennzahlenDto.Kostenstelle(12L, "Fuhrpark", "GEMEINKOSTEN", null, false),
                        null, null, null, null, null, 2, List.of(), List.of()));

        mockMvc.perform(get(BASIS + "/12/kennzahlen"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"kostenstelle":{"id":12,"bezeichnung":"Fuhrpark","typ":"GEMEINKOSTEN","beschreibung":null,
                         "aktiv":false},
                         "jahr":null,"monat":null,"summe":null,"summeVorjahr":null,"anzahl":null,
                         "anzahlOhneDatum":2,"monate":[],"lieferanten":[]}""", org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    @WithMockUser
    @DisplayName("Kennzahlen: ungültiges Jahr, ungültiger Monat, Monat ohne Jahr → 400 mit Meldung")
    void kennzahlenUngueltig() throws Exception {
        mockMvc.perform(get(BASIS + "/12/kennzahlen").param("jahr", "1999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte ein Jahr zwischen 2000 und 2100 wählen."));
        mockMvc.perform(get(BASIS + "/12/kennzahlen").param("jahr", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte ein Jahr zwischen 2000 und 2100 wählen."));
        mockMvc.perform(get(BASIS + "/12/kennzahlen").param("jahr", "2026").param("monat", "13"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte einen Monat von 1 bis 12 wählen."));
        mockMvc.perform(get(BASIS + "/12/kennzahlen").param("monat", "3"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bitte zum Monat auch ein Jahr wählen."));
        verify(service, org.mockito.Mockito.never()).kennzahlen(anyLong(), any(), any());
    }

    @Test
    @WithMockUser
    @DisplayName("Unbekannte Kostenstelle (auch 0, -1, größte Zahl): 404 mit Meldung; Text statt Zahl: 400")
    void unbekannteKostenstelle() throws Exception {
        var gibtEsNicht = new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Kostenstelle gibt es nicht mehr.");
        given(service.kennzahlen(anyLong(), any(), any())).willThrow(gibtEsNicht);
        given(service.buchungen(anyLong(), any(), any())).willThrow(gibtEsNicht);
        given(service.export(anyLong(), any(), any())).willThrow(gibtEsNicht);

        for (String id : List.of("0", "-1", String.valueOf(Long.MAX_VALUE), "77")) {
            for (String rest : List.of("/kennzahlen?jahr=2026", "/buchungen", "/buchungen/export")) {
                mockMvc.perform(get(BASIS + "/" + id + rest))
                        .andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.message").value("Diese Kostenstelle gibt es nicht mehr."));
            }
        }
        mockMvc.perform(get(BASIS + "/abc/buchungen")).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASIS + "/1%20OR%201=1/buchungen")).andExpect(status().isBadRequest());
    }

    // ---------- Buchungsliste ----------

    @Test
    @WithMockUser
    @DisplayName("Buchungen: Antwort wie im Vertrag")
    void buchungen() throws Exception {
        given(service.buchungen(eq(12L), any(), eq(SICHT))).willReturn(new KostenstellenBuchungenSeiteDto(List.of(
                new KostenstellenBuchungDto("LIEFERANT_DOKUMENT-812", "LIEFERANT_DOKUMENT", LocalDate.of(2026, 3, 14),
                        5L, "Muster GmbH", "RE-4711", "<script>alert(1)</script>", new BigDecimal("300.00"),
                        new BigDecimal("100.00"), 50.0, 3, 2025, "RECHNUNG", 812L, null,
                        "/api/lieferant-dokumente/812/download", "rechnung.pdf", "application/pdf"),
                new KostenstellenBuchungDto("BELEG_DIREKT-7", "BELEG_DIREKT", null, null, null, null, null,
                        BigDecimal.TEN, BigDecimal.TEN, null, null, null, null, null, 7L, null, null, null)),
                140, new BigDecimal("12345.67"), 0, 25, "Muster GmbH"));

        mockMvc.perform(get(BASIS + "/12/buchungen").param("jahr", "2026"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.gesamt").value(140))
                .andExpect(jsonPath("$.summe").value(12345.67))
                .andExpect(jsonPath("$.seite").value(0))
                .andExpect(jsonPath("$.seitenGroesse").value(25))
                .andExpect(jsonPath("$.lieferantName").value("Muster GmbH"))
                .andExpect(jsonPath("$.eintraege[0].schluessel").value("LIEFERANT_DOKUMENT-812"))
                .andExpect(jsonPath("$.eintraege[0].quelle").value("LIEFERANT_DOKUMENT"))
                .andExpect(jsonPath("$.eintraege[0].datum").value("2026-03-14"))
                .andExpect(jsonPath("$.eintraege[0].lieferantId").value(5))
                .andExpect(jsonPath("$.eintraege[0].lieferantName").value("Muster GmbH"))
                .andExpect(jsonPath("$.eintraege[0].nummer").value("RE-4711"))
                // JSON, kein HTML: der Text kommt unverändert als Zeichenkette, die Oberfläche zeigt ihn als Text
                .andExpect(jsonPath("$.eintraege[0].beschreibung").value("<script>alert(1)</script>"))
                .andExpect(jsonPath("$.eintraege[0].betrag").value(300.00))
                .andExpect(jsonPath("$.eintraege[0].betragImZeitraum").value(100.00))
                .andExpect(jsonPath("$.eintraege[0].prozent").value(50.0))
                .andExpect(jsonPath("$.eintraege[0].streckungJahre").value(3))
                .andExpect(jsonPath("$.eintraege[0].streckungStartJahr").value(2025))
                .andExpect(jsonPath("$.eintraege[0].dokumentTyp").value("RECHNUNG"))
                .andExpect(jsonPath("$.eintraege[0].dokumentId").value(812))
                .andExpect(jsonPath("$.eintraege[0].belegId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.eintraege[0].dateiUrl").value("/api/lieferant-dokumente/812/download"))
                .andExpect(jsonPath("$.eintraege[0].dateiName").value("rechnung.pdf"))
                .andExpect(jsonPath("$.eintraege[0].mimeType").value("application/pdf"))
                .andExpect(jsonPath("$.eintraege[1].datum").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.eintraege[1].prozent").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.eintraege[1].dateiUrl").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    @WithMockUser
    @DisplayName("Buchungen: Filter kommen geprüft beim Service an; Seite und Größe werden begrenzt")
    void buchungenFilterUndGrenzen() throws Exception {
        given(service.buchungen(anyLong(), any(), any())).willReturn(leereSeite());
        ArgumentCaptor<KostenstellenBuchungsAnfrage> anfrage = ArgumentCaptor
                .forClass(KostenstellenBuchungsAnfrage.class);

        mockMvc.perform(get(BASIS + "/12/buchungen").param("jahr", "2026").param("monat", "3")
                .param("suche", " '; DROP TABLE firma_kostenstelle; -- ").param("lieferantId", "5")
                .param("quelle", "BELEG").param("sortierung", "BETRAG_AB").param("page", "-1")
                .param("size", "100000")).andExpect(status().isOk());
        mockMvc.perform(get(BASIS + "/12/buchungen")).andExpect(status().isOk());
        mockMvc.perform(get(BASIS + "/12/buchungen").param("page", "2147483647")).andExpect(status().isOk());

        verify(service, org.mockito.Mockito.times(3)).buchungen(eq(12L), anfrage.capture(), eq(SICHT));
        assertThat(anfrage.getAllValues().get(2).seite()).isEqualTo(1_000_000);
        assertThat(anfrage.getAllValues().get(2).versatz()).isEqualTo(25_000_000);
        // der Suchbegriff bleibt Text und geht als Parameter in die Abfrage
        assertThat(anfrage.getAllValues().get(0)).isEqualTo(new KostenstellenBuchungsAnfrage(2026, 3,
                "'; DROP TABLE firma_kostenstelle; --", 5L, Quelle.BELEG, Sortierung.BETRAG_AB, 0, 100));
        assertThat(anfrage.getAllValues().get(1)).isEqualTo(new KostenstellenBuchungsAnfrage(null, null, null, null,
                null, Sortierung.DATUM_AB, 0, 25));
    }

    @Test
    @WithMockUser
    @DisplayName("Buchungen und Export: ungültige Eingaben → 400 mit Meldung")
    void buchungenUngueltig() throws Exception {
        for (String pfad : List.of(BASIS + "/12/buchungen", BASIS + "/12/buchungen/export")) {
            mockMvc.perform(get(pfad).param("monat", "3"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte zum Monat auch ein Jahr wählen."));
            mockMvc.perform(get(pfad).param("jahr", "2101"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte ein Jahr zwischen 2000 und 2100 wählen."));
            mockMvc.perform(get(pfad).param("suche", "x".repeat(201)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Der Suchbegriff ist zu lang."));
            mockMvc.perform(get(pfad).param("suche", "x".repeat(10001))).andExpect(status().isBadRequest());
            for (String lieferantId : List.of("0", "-1", "abc")) {
                mockMvc.perform(get(pfad).param("lieferantId", lieferantId))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.message").value("Diesen Lieferanten gibt es nicht."));
            }
            mockMvc.perform(get(pfad).param("quelle", "KASSE"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Diese Auswahl gibt es nicht."));
            mockMvc.perform(get(pfad).param("sortierung", "name; DROP TABLE x"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Diese Auswahl gibt es nicht."));
        }
        mockMvc.perform(get(BASIS + "/12/buchungen").param("size", "abc")).andExpect(status().isBadRequest());
        verify(service, org.mockito.Mockito.never()).buchungen(anyLong(), any(), any());
        verify(service, org.mockito.Mockito.never()).export(anyLong(), any(), any());
    }

    // ---------- Export ----------

    @Test
    @WithMockUser
    @DisplayName("Export: CSV als Anhang mit sicherem Dateinamen, gleiche Filter wie die Liste")
    void export() throws Exception {
        byte[] csv = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a', ';', 'b' };
        given(service.export(eq(12L), any(), eq(SICHT)))
                .willReturn(new KostenstellenAuswertungService.ExportDatei("Kostenstelle-Fuhrpark-2026.csv", csv));
        ArgumentCaptor<KostenstellenBuchungsAnfrage> anfrage = ArgumentCaptor
                .forClass(KostenstellenBuchungsAnfrage.class);

        mockMvc.perform(get(BASIS + "/12/buchungen/export").param("jahr", "2026").param("suche", "Muster")
                .param("quelle", "LIEFERANTENRECHNUNG").param("sortierung", "DATUM_AUF"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"Kostenstelle-Fuhrpark-2026.csv\""))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(content().bytes(csv));

        verify(service).export(eq(12L), anfrage.capture(), eq(SICHT));
        assertThat(anfrage.getValue().jahr()).isEqualTo(2026);
        assertThat(anfrage.getValue().suche()).isEqualTo("Muster");
        assertThat(anfrage.getValue().quelle()).isEqualTo(Quelle.LIEFERANTENRECHNUNG);
        assertThat(anfrage.getValue().sortierung()).isEqualTo(Sortierung.DATUM_AUF);
    }

    // ---------- Übersicht (bisheriger Pfad) ----------

    @Test
    @WithMockUser
    @DisplayName("Übersicht aller Kostenstellen: bisheriger Pfad und bisheriges JSON")
    void auswertungUnterAltemPfad() throws Exception {
        given(service.auswertung(2026, 3, SICHT)).willReturn(List.of(new KostenstelleAuswertungDto(5L, "Fuhrpark",
                "GEMEINKOSTEN", "Autos", true, false, new BigDecimal("150.00"), new BigDecimal("40.00"), 2)));
        given(service.auswertung(2026, null, SICHT)).willReturn(List.of());

        mockMvc.perform(get(ALT).param("jahr", "2026").param("monat", "3"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"id":5,"bezeichnung":"Fuhrpark","typ":"GEMEINKOSTEN","beschreibung":"Autos",
                          "istFixkosten":true,"istInvestition":false,"summeDiesesJahr":150.00,"summeVorjahr":40.00,
                          "anzahlDiesesJahr":2}]""", org.springframework.test.json.JsonCompareMode.STRICT));
        mockMvc.perform(get(ALT).param("jahr", "2026")).andExpect(status().isOk()).andExpect(content().json("[]"));
        mockMvc.perform(get(ALT)).andExpect(status().isBadRequest());
        for (String monat : List.of("0", "13", "-1")) {
            mockMvc.perform(get(ALT).param("jahr", "2026").param("monat", monat))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte einen Monat von 1 bis 12 wählen."));
        }
        // das Jahr bleibt auf diesem Pfad frei (die Erfolgsanalyse nutzt ihn)
        given(service.auswertung(1990, 12, SICHT)).willReturn(List.of());
        mockMvc.perform(get(ALT).param("jahr", "1990").param("monat", "12")).andExpect(status().isOk());
        verify(service, org.mockito.Mockito.times(6)).sicht(isNull(), any());
    }
}
