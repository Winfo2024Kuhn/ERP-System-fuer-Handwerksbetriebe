package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Charakterisierungstest (Langzeitkrankmeldung, Abschnitt 1 / Task 2).
 *
 * Friert {@code GET /api/zeitverwaltung/kalender} zahlengenau ein - Task 11
 * stellt die Sollstunden-/Ist-Stunden-Ermittlung auf {@code TagesSollService}
 * um (siehe "Bewusste Verhaltensaenderungen" im Plan, Punkt 1).
 *
 * <p><b>Task 11 hat den einzigen bewusst geaenderten Wert in dieser Klasse
 * gefixt:</b> der Controller lieferte bis Task 11 an jedem Feiertag - auch
 * einem halben wie Heiligabend - die vollen Sollstunden als Ist-Stunden,
 * waehrend die Monatsuebersicht
 * ({@link org.example.kalkulationsprogramm.service.MonatsSaldoService})
 * korrekt halbiert. Ergebnis: +4h Phantom-Ueberstunden am halben Feiertag,
 * und der Kalender widersprach der Monatsuebersicht. Die Zusicherung
 * {@code tage[23].istStunden} ist deshalb (und AUSSCHLIESSLICH deshalb) von
 * {@code 8} auf {@code 4.00} geaendert - siehe Kommentar direkt an der
 * Zusicherung unten. Alle anderen Zusicherungen sind unveraendert und bleiben
 * Regressionsschutz.
 *
 * Dummy-Daten (DSGVO): Max Mustermann, ID 1.
 */
@WebMvcTest(ZeitverwaltungController.class)
@AutoConfigureMockMvc(addFilters = false)
class TagesSollCharakterisierungKalenderTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ZeitbuchungRepository zeitbuchungRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.AbwesenheitRepository abwesenheitRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.MitarbeiterRepository mitarbeiterRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.FeiertagService feiertagService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.ZeitkontoService zeitkontoService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.ZeitkontoWechselService zeitkontoWechselService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.ProjektAuswertungPdfService projektAuswertungPdfService;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ProjektRepository projektRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository arbeitsgangStundensatzRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.repository.ArbeitsgangRepository arbeitsgangRepository;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.ZeitbuchungAuditService auditService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService angemeldeterMitarbeiter;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.MonatsSaldoService monatsSaldoService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.MonatsSaldoWarmupService monatsSaldoWarmupService;
    @MockitoBean
    private org.example.kalkulationsprogramm.service.TagesSollService tagesSollService;

    @Test
    void dezember2026_liefertHeutigenStandFuerSollUndIstStunden() throws Exception {
        Mitarbeiter mitarbeiter = new Mitarbeiter();
        mitarbeiter.setId(1L);
        mitarbeiter.setVorname("Max");
        mitarbeiter.setNachname("Mustermann");

        // 24.12.2026 = halber Feiertag (Heiligabend), 25.12.2026 = voller Feiertag.
        Feiertag heiligabend = Feiertag.halberFeiertag(LocalDate.of(2026, 12, 24), "Heiligabend");
        Feiertag ersterWeihnachtstag = new Feiertag(LocalDate.of(2026, 12, 25), "1. Weihnachtstag");

        given(feiertagService.getFeiertageZwischen(any(), any()))
                .willReturn(List.of(heiligabend, ersterWeihnachtstag));
        given(zeitkontoService.berechneSollstundenFuerMonat(anyLong(), any(Integer.class), any(Integer.class)))
                .willReturn(new BigDecimal("168.00"));
        given(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitAfter(anyLong(), any()))
                .willReturn(List.of());
        given(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(anyLong(), any(), any()))
                .willReturn(List.of());
        // arbeitsSollJeTag/feiertagsGutschriftJeTag bilden nach, was
        // TagesSollService (Task 3, seit Abschnitt 4 als Zeitraum-Variante -
        // siehe Kontext-Log) fuer einen Monat ohne laufende Wiedereingliederung
        // liefert: an Werktagen die volle Tagesbasis als arbeitsSoll, am vollen
        // Feiertag (25.12.) 0 arbeitsSoll/volle Gutschrift, am halben Feiertag
        // (24.12.) halbes arbeitsSoll/halbe Gutschrift (Fachentscheidung
        // 12.10.2026: der halbe Tag bleibt zu arbeiten).
        //
        // Nachbesserung Abschnitt 4, Befund 2: der Stub wertet den
        // tatsaechlich uebergebenen Zeitraum (von/bis-Argumente der
        // Invocation) aus, statt eine feste Dezember-2026-Map unabhaengig
        // davon zurueckzugeben. Mit `any(), any()` fuer von/bis UND einer
        // festen Rueckgabe wuerde der Test blind fuer einen falschen
        // Zeitraum, den der Controller an TagesSollService uebergibt - die
        // Tage im Kalender kaemen trotzdem aus der (zufaellig passenden)
        // festen Map. Mutationsprobe (siehe Report): Zeitraum in
        // ZeitverwaltungController.getKalender testweise um sechs Monate
        // verschoben - mit der alten festen Rueckgabe blieb der Test gruen,
        // mit dieser Auswertung wird er rot.
        given(tagesSollService.arbeitsSollJeTag(anyLong(), any(), any()))
                .willAnswer(inv -> arbeitsSollJeTagFuer(inv.getArgument(1), inv.getArgument(2)));
        given(tagesSollService.feiertagsGutschriftJeTag(anyLong(), any(), any()))
                .willAnswer(inv -> feiertagsGutschriftJeTagFuer(inv.getArgument(1), inv.getArgument(2)));
        // Die Monatssummen des Kalenders kommen seit dem Korrektur-Bugfix aus dem
        // MonatsSaldo statt aus einer eigenen Summe ueber die Tageszeilen (der
        // alte Weg liess Zeitkonto-Korrekturen aus). Dieser Test sichert
        // ausschliesslich die Tageszeilen zu - der Stub verhindert nur die NPE
        // und laesst alle Zusicherungen unten unveraendert.
        org.example.kalkulationsprogramm.domain.MonatsSaldo dezember =
                new org.example.kalkulationsprogramm.domain.MonatsSaldo();
        dezember.setJahr(2026);
        dezember.setMonat(12);
        dezember.setIstStunden(BigDecimal.ZERO);
        dezember.setSollStunden(new BigDecimal("168.00"));
        dezember.setAbwesenheitsStunden(BigDecimal.ZERO);
        dezember.setFeiertagsStunden(new BigDecimal("12.00"));
        dezember.setKorrekturStunden(BigDecimal.ZERO);
        dezember.setFestgeschrieben(false);
        given(monatsSaldoService.berechneOhneSpeichern(1L, 2026, 12)).willReturn(dezember);

        // 1.12.2026 ist ein Dienstag -> tage[0].
        mockMvc.perform(get("/api/zeitverwaltung/kalender")
                        .param("mitarbeiterId", "1")
                        .param("jahr", "2026")
                        .param("monat", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tage[0].datum").value("2026-12-01"))
                .andExpect(jsonPath("$.tage[0].sollStunden").value(8.00))
                .andExpect(jsonPath("$.tage[23].datum").value("2026-12-24"))
                // Halber Feiertag: der halbe Tag bleibt zu arbeiten (Fachentscheidung 12.10.2026).
                .andExpect(jsonPath("$.tage[23].sollStunden").value(4.00))
                .andExpect(jsonPath("$.tage[24].datum").value("2026-12-25"))
                .andExpect(jsonPath("$.tage[24].sollStunden").value(0))
                .andExpect(jsonPath("$.tage[0].feiertagsStunden").value(0))
                .andExpect(jsonPath("$.tage[23].feiertagsStunden").value(4.00))
                .andExpect(jsonPath("$.tage[24].feiertagsStunden").value(8.00))
                // Bugfix (Task 11, siehe Plan "Bewusste Verhaltensaenderungen" Punkt 1):
                // der alte Wert 8.00 war der Bug - der Controller rechnete die
                // Ist-Stunden am Feiertag NICHT halbiert, obwohl der 24.12. laut
                // feiertagService.halbTag=true nur ein halber Feiertag ist, und
                // schrieb dadurch +4h Phantom-Ueberstunden gut. Der neue Wert 4.00
                // kommt aus TagesSollService.feiertagsGutschrift und stimmt jetzt mit
                // der Monatsuebersicht (MonatsSaldoService: Soll 8 / Gutschrift 4 ->
                // 4 h zu arbeiten) ueberein.
                .andExpect(jsonPath("$.tage[23].istStunden").value(4.00));
    }

    @Test
    void zeitausgleichSchreibtImKalenderNichtsGutUrlaubSchon() throws Exception {
        given(feiertagService.getFeiertageZwischen(any(), any())).willReturn(List.of());
        given(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitAfter(anyLong(), any())).willReturn(List.of());
        given(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(anyLong(), any(), any())).willReturn(List.of(
                abwesenheit(1L, LocalDate.of(2026, 12, 1), org.example.kalkulationsprogramm.domain.AbwesenheitsTyp.ZEITAUSGLEICH),
                abwesenheit(2L, LocalDate.of(2026, 12, 2), org.example.kalkulationsprogramm.domain.AbwesenheitsTyp.URLAUB)));
        given(tagesSollService.arbeitsSollJeTag(anyLong(), any(), any()))
                .willAnswer(inv -> arbeitsSollJeTagFuer(inv.getArgument(1), inv.getArgument(2)));
        given(tagesSollService.feiertagsGutschriftJeTag(anyLong(), any(), any()))
                .willAnswer(inv -> feiertagsGutschriftJeTagFuer(inv.getArgument(1), inv.getArgument(2)));
        org.example.kalkulationsprogramm.domain.MonatsSaldo dezember =
                new org.example.kalkulationsprogramm.domain.MonatsSaldo();
        dezember.setJahr(2026);
        dezember.setMonat(12);
        given(monatsSaldoService.berechneOhneSpeichern(1L, 2026, 12)).willReturn(dezember);

        mockMvc.perform(get("/api/zeitverwaltung/kalender")
                        .param("mitarbeiterId", "1").param("jahr", "2026").param("monat", "12"))
                .andExpect(status().isOk())
                // Zeitausgleich baut Überstunden ab: kein Ist, der Tag geht mit −Soll ins Plus/Minus.
                .andExpect(jsonPath("$.tage[0].istStunden").value(0))
                .andExpect(jsonPath("$.tage[1].istStunden").value(8.00));
    }

    private static org.example.kalkulationsprogramm.domain.Abwesenheit abwesenheit(long id, LocalDate datum,
            org.example.kalkulationsprogramm.domain.AbwesenheitsTyp typ) {
        var a = new org.example.kalkulationsprogramm.domain.Abwesenheit();
        a.setId(id);
        a.setDatum(datum);
        a.setTyp(typ);
        a.setStunden(new BigDecimal("8.00"));
        return a;
    }

    /** Siehe Kommentar am Stub oben (Nachbesserung Abschnitt 4, Befund 2). */
    private static Map<LocalDate, BigDecimal> arbeitsSollJeTagFuer(LocalDate von, LocalDate bis) {
        Map<LocalDate, BigDecimal> ergebnis = new LinkedHashMap<>();
        for (LocalDate tag = von; !tag.isAfter(bis); tag = tag.plusDays(1)) {
            if (tag.equals(LocalDate.of(2026, 12, 24))) {
                ergebnis.put(tag, new BigDecimal("4.00"));
            } else if (tag.equals(LocalDate.of(2026, 12, 25))) {
                ergebnis.put(tag, BigDecimal.ZERO);
            } else {
                int wochentag = tag.getDayOfWeek().getValue();
                ergebnis.put(tag, wochentag <= 5 ? new BigDecimal("8.00") : BigDecimal.ZERO);
            }
        }
        return ergebnis;
    }

    /** Siehe Kommentar am Stub oben (Nachbesserung Abschnitt 4, Befund 2). */
    private static Map<LocalDate, BigDecimal> feiertagsGutschriftJeTagFuer(LocalDate von, LocalDate bis) {
        Map<LocalDate, BigDecimal> ergebnis = new LinkedHashMap<>();
        for (LocalDate tag = von; !tag.isAfter(bis); tag = tag.plusDays(1)) {
            if (tag.equals(LocalDate.of(2026, 12, 24))) {
                ergebnis.put(tag, new BigDecimal("4.00"));
            } else if (tag.equals(LocalDate.of(2026, 12, 25))) {
                ergebnis.put(tag, new BigDecimal("8.00"));
            } else {
                ergebnis.put(tag, BigDecimal.ZERO);
            }
        }
        return ergebnis;
    }
}
