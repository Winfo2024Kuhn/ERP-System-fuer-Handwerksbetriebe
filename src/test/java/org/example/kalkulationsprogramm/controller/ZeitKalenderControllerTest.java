package org.example.kalkulationsprogramm.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc-Tests für {@link ZeitKalenderController} (aus dem früheren ZeitverwaltungControllerTest,
 * Issue #451), mit der echten Tagesrechnung {@link org.example.kalkulationsprogramm.service.kalender.KalenderTage}.
 * Schwerpunkt: Der Kalender liefert für Abwesenheiten die echte {@code abwesenheitId}, damit das
 * Frontend Krankheit/Urlaub serverseitig löschen kann; Monatssummen kommen aus dem MonatsSaldo.
 */
@WebMvcTest(ZeitKalenderController.class)
@Import(org.example.kalkulationsprogramm.service.kalender.KalenderTage.class)
@AutoConfigureMockMvc(addFilters = false)
class ZeitKalenderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ZeitbuchungRepository zeitbuchungRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.AbwesenheitRepository abwesenheitRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.FeiertagService feiertagService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.ZeitkontoService zeitkontoService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.MonatsSaldoService monatsSaldoService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.TagesSollService tagesSollService;

    /**
     * Baut den MonatsSaldo, den der Kalender seit dem Korrektur-Bugfix als einzige
     * Quelle fuer die Monatssummen verwendet (vorher summierte der Controller die
     * Tageszeilen selbst und liess dabei Zeitkonto-Korrekturen aus).
     */
    private static org.example.kalkulationsprogramm.domain.MonatsSaldo monatsSaldo(
            int jahr, int monat, String ist, String soll, String abwesenheit, String feiertag, String korrektur) {
        org.example.kalkulationsprogramm.domain.MonatsSaldo saldo =
                new org.example.kalkulationsprogramm.domain.MonatsSaldo();
        saldo.setJahr(jahr);
        saldo.setMonat(monat);
        saldo.setIstStunden(new BigDecimal(ist));
        saldo.setSollStunden(new BigDecimal(soll));
        saldo.setAbwesenheitsStunden(new BigDecimal(abwesenheit));
        saldo.setFeiertagsStunden(new BigDecimal(feiertag));
        saldo.setKorrekturStunden(new BigDecimal(korrektur));
        saldo.setFestgeschrieben(false);
        return saldo;
    }

    /** Baut eine Je-Tag-Map mit einem konstanten Wert fuer jeden Tag im Zeitraum (inklusive). */
    private static Map<LocalDate, BigDecimal> konstanteJeTag(LocalDate von, LocalDate bis, BigDecimal wert) {
        Map<LocalDate, BigDecimal> ergebnis = new LinkedHashMap<>();
        for (LocalDate tag = von; !tag.isAfter(bis); tag = tag.plusDays(1)) {
            ergebnis.put(tag, wert);
        }
        return ergebnis;
    }

    @Test
    void getKalender_LiefertEchteAbwesenheitIdFuerKrankheit() throws Exception {
        Mitarbeiter mitarbeiter = new Mitarbeiter();
        mitarbeiter.setId(1L);
        mitarbeiter.setVorname("Max");
        mitarbeiter.setNachname("Mustermann");

        Abwesenheit krankheit = new Abwesenheit();
        krankheit.setId(42L);
        krankheit.setMitarbeiter(mitarbeiter);
        krankheit.setTyp(AbwesenheitsTyp.KRANKHEIT);
        krankheit.setDatum(LocalDate.of(2025, 6, 2)); // Montag
        krankheit.setStunden(new BigDecimal("5.00"));
        krankheit.setNotiz("Krankheit (abzgl. 3 h gearbeitet)");

        given(feiertagService.getFeiertageZwischen(any(), any())).willReturn(List.of());
        given(zeitkontoService.berechneSollstundenFuerMonat(anyLong(), any(Integer.class), any(Integer.class)))
                .willReturn(new BigDecimal("160.00"));
        given(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitAfter(anyLong(), any()))
                .willReturn(List.of());
        given(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(anyLong(), any(), any()))
                .willReturn(List.of(krankheit));
        given(tagesSollService.arbeitsSollJeTag(anyLong(), any(), any())).willReturn(
                konstanteJeTag(LocalDate.of(2025, 6, 1), LocalDate.of(2025, 6, 30), new BigDecimal("8.00")));
        given(tagesSollService.feiertagsGutschriftJeTag(anyLong(), any(), any())).willReturn(
                konstanteJeTag(LocalDate.of(2025, 6, 1), LocalDate.of(2025, 6, 30), BigDecimal.ZERO));
        given(monatsSaldoService.berechneOhneSpeichern(1L, 2025, 6))
                .willReturn(monatsSaldo(2025, 6, "0.00", "160.00", "5.00", "0.00", "0.00"));

        mockMvc.perform(get("/api/zeitverwaltung/kalender")
                        .param("mitarbeiterId", "1")
                        .param("jahr", "2025")
                        .param("monat", "6"))
                .andExpect(status().isOk())
                // Bug-Fix: echte positive ID wird mitgeliefert (für DELETE /api/abwesenheit/{id})
                .andExpect(jsonPath("$..abwesenheitId", hasItem(42)))
                // Anzeige-ID bleibt negativ, um Abwesenheiten von echten Buchungen zu trennen
                .andExpect(jsonPath("$..buchungen[?(@.typ=='KRANKHEIT')].id", hasItem(-42)));
    }
    @Test
    void getKalender_WiedereingliederungReduziertSollStundenAnArbeitstag() throws Exception {
        // Waehrend einer laufenden Wiedereingliederung (Stufenplan) ersetzt die
        // reduzierte Stundenzahl das normale Tagessoll - TagesSollService.arbeitsSoll
        // kapselt das (Task 3). Der Controller muss den Wert unveraendert
        // durchreichen statt selbst aus dem Zeitkonto neu zu rechnen.
        Mitarbeiter mitarbeiter = new Mitarbeiter();
        mitarbeiter.setId(1L);
        mitarbeiter.setVorname("Max");
        mitarbeiter.setNachname("Mustermann");

        given(feiertagService.getFeiertageZwischen(any(), any())).willReturn(List.of());
        given(zeitkontoService.berechneSollstundenFuerMonat(anyLong(), any(Integer.class), any(Integer.class)))
                .willReturn(new BigDecimal("120.00"));
        given(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitAfter(anyLong(), any()))
                .willReturn(List.of());
        given(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(anyLong(), any(), any()))
                .willReturn(List.of());
        given(tagesSollService.feiertagsGutschriftJeTag(anyLong(), any(), any())).willReturn(
                konstanteJeTag(LocalDate.of(2025, 6, 1), LocalDate.of(2025, 6, 30), BigDecimal.ZERO));
        // 2.6.2025 (Montag, tage[1]) liegt in einer Wiedereingliederung mit 2h/Tag -
        // alle anderen Tage bleiben beim vollen Zeitkonto-Soll.
        Map<LocalDate, BigDecimal> sollJeTag = konstanteJeTag(LocalDate.of(2025, 6, 1), LocalDate.of(2025, 6, 30),
                new BigDecimal("8.00"));
        sollJeTag.put(LocalDate.of(2025, 6, 2), new BigDecimal("2.00"));
        given(tagesSollService.arbeitsSollJeTag(anyLong(), any(), any())).willReturn(sollJeTag);
        given(monatsSaldoService.berechneOhneSpeichern(1L, 2025, 6))
                .willReturn(monatsSaldo(2025, 6, "0.00", "120.00", "0.00", "0.00", "0.00"));

        mockMvc.perform(get("/api/zeitverwaltung/kalender")
                        .param("mitarbeiterId", "1")
                        .param("jahr", "2025")
                        .param("monat", "6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tage[1].datum").value("2025-06-02"))
                .andExpect(jsonPath("$.tage[1].sollStunden").value(2.00));
    }
    @Test
    void getKalender_HalberFeiertagLiefertHalbeIstStundenUndStimmtMitMonatsuebersichtUeberein() throws Exception {
        // Bugfix (siehe Plan "Bewusste Verhaltensaenderungen", Punkt 1): bisher
        // zaehlte auch ein halber Feiertag (z.B. Heiligabend) mit den VOLLEN
        // Sollstunden als Ist-Stunden, waehrend sollStundenMonat
        // (ZeitkontoService.berechneSollstundenFuerMonat) den halben Feiertag
        // schon immer korrekt halbierte - Ergebnis: +4h Phantom-Ueberstunden pro
        // halbem Feiertag und ein Kalender, der der Monatsuebersicht widersprach.
        // Dieser Test bildet nach, was in einem Monat passiert, in dem der halbe
        // Feiertag der einzige arbeitsrelevante Tag ist und nicht gearbeitet
        // wird. Seit der Fachentscheidung 12.10.2026 bleibt am halben Feiertag
        // der halbe Tag zu arbeiten: Soll 8, Gutschrift 4 -> -4, keine
        // Phantom-Ueberstunden und kein "ganzer Tag frei".
        Mitarbeiter mitarbeiter = new Mitarbeiter();
        mitarbeiter.setId(1L);
        mitarbeiter.setVorname("Max");
        mitarbeiter.setNachname("Mustermann");

        org.example.kalkulationsprogramm.domain.Feiertag heiligabend =
                org.example.kalkulationsprogramm.domain.Feiertag.halberFeiertag(
                        LocalDate.of(2026, 12, 24), "Heiligabend");

        given(feiertagService.getFeiertageZwischen(any(), any())).willReturn(List.of(heiligabend));
        given(zeitkontoService.berechneSollstundenFuerMonat(anyLong(), any(Integer.class), any(Integer.class)))
                .willReturn(new BigDecimal("8.00"));
        given(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitAfter(anyLong(), any()))
                .willReturn(List.of());
        given(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(anyLong(), any(), any()))
                .willReturn(List.of());
        // Steht stellvertretend fuer einen Monat, in dem der halbe Feiertag der
        // einzige arbeitsrelevante Tag ist: TagesSollService liefert dort
        // Soll 8, Gutschrift 4 und damit arbeitsSoll 4.
        Map<LocalDate, BigDecimal> arbeitsSollJeTag = konstanteJeTag(LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31), BigDecimal.ZERO);
        arbeitsSollJeTag.put(LocalDate.of(2026, 12, 24), new BigDecimal("4.00"));
        given(tagesSollService.arbeitsSollJeTag(anyLong(), any(), any())).willReturn(arbeitsSollJeTag);
        Map<LocalDate, BigDecimal> feiertagsGutschriftJeTag = konstanteJeTag(LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31), BigDecimal.ZERO);
        feiertagsGutschriftJeTag.put(LocalDate.of(2026, 12, 24), new BigDecimal("4.00"));
        given(tagesSollService.feiertagsGutschriftJeTag(anyLong(), any(), any()))
                .willReturn(feiertagsGutschriftJeTag);
        // Monatssummen kommen seit dem Korrektur-Bugfix aus dem MonatsSaldo: der
        // halbe Feiertag steht dort als Gutschrift 4.00 gegen ein Soll von 8.00.
        given(monatsSaldoService.berechneOhneSpeichern(1L, 2026, 12))
                .willReturn(monatsSaldo(2026, 12, "0.00", "8.00", "0.00", "4.00", "0.00"));

        mockMvc.perform(get("/api/zeitverwaltung/kalender")
                        .param("mitarbeiterId", "1")
                        .param("jahr", "2026")
                        .param("monat", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tage[23].datum").value("2026-12-24"))
                // Bugfix: bisher 8.00 (voller Tag als Ist gezaehlt), jetzt korrekt 4.00
                .andExpect(jsonPath("$.tage[23].istStunden").value(4.00))
                .andExpect(jsonPath("$.tage[23].sollStunden").value(4.00))
                .andExpect(jsonPath("$.istStundenMonat").value(4.00))
                .andExpect(jsonPath("$.sollStundenMonat").value(8.00))
                // Kalender und Monatsuebersicht widersprechen sich nicht:
                // Soll 8 / Ist 4 (nur Gutschrift) -> der halbe Tag fehlt noch.
                .andExpect(jsonPath("$.differenz").value(-4.00));
    }
    @Test
    void getKalender_ZaehltZeitkontoKorrekturenInDieMonatsdifferenz() throws Exception {
        // Regression: Der Kalender summierte die Monatswerte selbst aus den Tageszeilen
        // (Feiertagsgutschrift + Buchungen + Abwesenheiten) und liess dabei die
        // Zeitkonto-Korrekturen aus, waehrend der Monatsabschluss ueber
        // MonatsSaldo.getGesamtIst() sie mitzaehlt. Das Frontend waehlt je nach
        // Abschlussstatus die eine oder die andere Quelle - derselbe Monat zeigte
        // dadurch offen -7,69 h und festgeschrieben -29,79 h.
        //
        // Der Fall bildet einen realen Januar nach: 127,06 h gebucht, 19,25 h
        // Abwesenheit, 15,40 h Feiertagsgutschrift, 169,40 h Soll und eine
        // Korrektur ueber -22,10 h.
        Mitarbeiter mitarbeiter = new Mitarbeiter();
        mitarbeiter.setId(1L);
        mitarbeiter.setVorname("Max");
        mitarbeiter.setNachname("Mustermann");

        given(feiertagService.getFeiertageZwischen(any(), any())).willReturn(List.of());
        given(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitAfter(anyLong(), any()))
                .willReturn(List.of());
        given(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(anyLong(), any(), any()))
                .willReturn(List.of());
        given(tagesSollService.arbeitsSollJeTag(anyLong(), any(), any())).willReturn(
                konstanteJeTag(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), BigDecimal.ZERO));
        given(tagesSollService.feiertagsGutschriftJeTag(anyLong(), any(), any())).willReturn(
                konstanteJeTag(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), BigDecimal.ZERO));
        given(monatsSaldoService.berechneOhneSpeichern(1L, 2026, 1))
                .willReturn(monatsSaldo(2026, 1, "127.06", "169.40", "19.25", "15.40", "-22.10"));

        mockMvc.perform(get("/api/zeitverwaltung/kalender")
                        .param("mitarbeiterId", "1")
                        .param("jahr", "2026")
                        .param("monat", "1"))
                .andExpect(status().isOk())
                // Die Korrektur ist jetzt eigenstaendig ausgewiesen, damit die
                // Monatssumme gegen die Tageszeilen erklaerbar bleibt.
                .andExpect(jsonPath("$.korrekturStundenMonat").value(-22.10))
                // 127,06 + 19,25 + 15,40 - 22,10 = 139,61 (vorher 161,71 ohne Korrektur)
                .andExpect(jsonPath("$.istStundenMonat").value(139.61))
                .andExpect(jsonPath("$.sollStundenMonat").value(169.40))
                // 139,61 - 169,40 = -29,79 (vorher faelschlich -7,69)
                .andExpect(jsonPath("$.differenz").value(-29.79));
    }
}
