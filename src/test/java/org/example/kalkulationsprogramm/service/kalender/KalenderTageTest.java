package org.example.kalkulationsprogramm.service.kalender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Schreibt die Tagesrechnung des Zeitkalenders fest, wie sie bis Issue #451 im
 * {@code ZeitverwaltungController.getKalender} stand: Soll, Feiertagsgutschrift, Ist
 * (Gutschrift + Abwesenheit mit Ist-Gutschrift + Arbeitsbuchungen ohne Pause) und die
 * Abwesenheiten als virtuelle Einträge. Dummy-Daten: Max Mustermann.
 */
@ExtendWith(MockitoExtension.class)
class KalenderTageTest {

    private static final long MITARBEITER_ID = 1L;
    private static final YearMonth JUNI_2025 = YearMonth.of(2025, 6);
    private static final LocalDate ERSTER = LocalDate.of(2025, 6, 1);
    private static final LocalDate LETZTER = LocalDate.of(2025, 6, 30);

    @Mock private FeiertagService feiertagService;
    @Mock private ZeitbuchungRepository zeitbuchungRepository;
    @Mock private AbwesenheitRepository abwesenheitRepository;
    @Mock private TagesSollService tagesSollService;

    @InjectMocks private KalenderTage kalenderTage;

    private final Mitarbeiter max = new Mitarbeiter();

    @BeforeEach
    void setUp() {
        max.setId(MITARBEITER_ID);
        max.setVorname("Max");
        max.setNachname("Mustermann");
    }

    private void stubbe(List<Feiertag> feiertage, List<Zeitbuchung> buchungen, List<Abwesenheit> abwesenheiten,
            Map<LocalDate, BigDecimal> soll, Map<LocalDate, BigDecimal> gutschrift) {
        given(feiertagService.getFeiertageZwischen(ERSTER, LETZTER)).willReturn(feiertage);
        given(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitAfter(MITARBEITER_ID, ERSTER.atStartOfDay()))
                .willReturn(buchungen);
        given(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(MITARBEITER_ID, ERSTER, LETZTER))
                .willReturn(abwesenheiten);
        given(tagesSollService.arbeitsSollJeTag(MITARBEITER_ID, ERSTER, LETZTER)).willReturn(soll);
        given(tagesSollService.feiertagsGutschriftJeTag(MITARBEITER_ID, ERSTER, LETZTER)).willReturn(gutschrift);
    }

    private static Map<LocalDate, BigDecimal> jeTag(BigDecimal wert) {
        Map<LocalDate, BigDecimal> ergebnis = new LinkedHashMap<>();
        for (LocalDate tag = ERSTER; !tag.isAfter(LETZTER); tag = tag.plusDays(1)) {
            ergebnis.put(tag, wert);
        }
        return ergebnis;
    }

    private Zeitbuchung buchung(long id, LocalDateTime start, LocalDateTime ende, BuchungsTyp typ) {
        Projekt projekt = new Projekt();
        projekt.setId(5L);
        projekt.setBauvorhaben("Geländer Musterstraße");
        Zeitbuchung b = new Zeitbuchung();
        b.setId(id);
        b.setMitarbeiter(max);
        b.setProjekt(typ == BuchungsTyp.PAUSE ? null : projekt);
        b.setStartZeit(start);
        b.setEndeZeit(ende);
        b.setTyp(typ);
        return b;
    }

    private Abwesenheit abwesenheit(long id, LocalDate datum, AbwesenheitsTyp typ, String stunden) {
        Abwesenheit a = new Abwesenheit();
        a.setId(id);
        a.setMitarbeiter(max);
        a.setDatum(datum);
        a.setTyp(typ);
        a.setStunden(stunden == null ? null : new BigDecimal(stunden));
        a.setNotiz("Notiz " + typ.name());
        return a;
    }

    private static Map<String, Object> tag(KalenderTage.Monat monat, int tagImMonat) {
        return monat.tage().get(tagImMonat - 1);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> buchungenAm(KalenderTage.Monat monat, int tagImMonat) {
        return (List<Map<String, Object>>) tag(monat, tagImMonat).get("buchungen");
    }

    @Test
    void liefertJedenTagDesMonatsMitDatumUndWochentag() {
        stubbe(List.of(), List.of(), List.of(), jeTag(new BigDecimal("8.00")), jeTag(BigDecimal.ZERO));

        KalenderTage.Monat monat = kalenderTage.fuer(MITARBEITER_ID, JUNI_2025);

        assertThat(monat.tage()).hasSize(30);
        assertThat(tag(monat, 1)).containsEntry("datum", "2025-06-01").containsEntry("wochentag", 7);
        assertThat(tag(monat, 2)).containsEntry("datum", "2025-06-02").containsEntry("wochentag", 1);
        assertThat(tag(monat, 2).keySet()).containsExactly("datum", "wochentag", "istFeiertag", "feiertagName",
                "sollStunden", "feiertagsStunden", "buchungen", "istStunden");
        assertThat(tag(monat, 2)).containsEntry("istFeiertag", false).containsEntry("feiertagName", null)
                .containsEntry("sollStunden", new BigDecimal("8.00"))
                .containsEntry("istStunden", BigDecimal.ZERO);
        assertThat(buchungenAm(monat, 2)).isEmpty();
        assertThat(monat.feiertage()).isEmpty();
    }

    @Test
    void feiertagSetztNameUndSchreibtNurDieGutschriftAlsIstGut() {
        Feiertag fronleichnam = new Feiertag(LocalDate.of(2025, 6, 19), "Fronleichnam");
        Feiertag halberTag = Feiertag.halberFeiertag(LocalDate.of(2025, 6, 20), "Halber Tag");
        Map<LocalDate, BigDecimal> soll = jeTag(new BigDecimal("8.00"));
        soll.put(fronleichnam.getDatum(), BigDecimal.ZERO);
        soll.put(halberTag.getDatum(), new BigDecimal("4.00"));
        Map<LocalDate, BigDecimal> gutschrift = jeTag(BigDecimal.ZERO);
        gutschrift.put(fronleichnam.getDatum(), new BigDecimal("8.00"));
        gutschrift.put(halberTag.getDatum(), new BigDecimal("4.00"));
        stubbe(List.of(fronleichnam, halberTag), List.of(), List.of(), soll, gutschrift);

        KalenderTage.Monat monat = kalenderTage.fuer(MITARBEITER_ID, JUNI_2025);

        assertThat(tag(monat, 19)).containsEntry("istFeiertag", true)
                .containsEntry("feiertagName", "Fronleichnam")
                .containsEntry("sollStunden", BigDecimal.ZERO)
                .containsEntry("feiertagsStunden", new BigDecimal("8.00"))
                .containsEntry("istStunden", new BigDecimal("8.00"));
        assertThat(tag(monat, 20)).containsEntry("feiertagName", "Halber Tag")
                .containsEntry("sollStunden", new BigDecimal("4.00"))
                .containsEntry("istStunden", new BigDecimal("4.00"));
        assertThat(monat.feiertage()).containsExactly(fronleichnam, halberTag);
    }

    @Test
    void istZaehltArbeitsbuchungenAberKeinePausen() {
        List<Zeitbuchung> buchungen = List.of(
                buchung(10L, LocalDateTime.of(2025, 6, 2, 7, 0), LocalDateTime.of(2025, 6, 2, 12, 0), BuchungsTyp.ARBEIT),
                buchung(11L, LocalDateTime.of(2025, 6, 2, 12, 0), LocalDateTime.of(2025, 6, 2, 12, 30), BuchungsTyp.PAUSE),
                // 12:30 bis 15:50 = 200 Minuten = 3,33 h (kaufmännisch gerundet je Buchung)
                buchung(12L, LocalDateTime.of(2025, 6, 2, 12, 30), LocalDateTime.of(2025, 6, 2, 15, 50), BuchungsTyp.ARBEIT),
                // Laufende Buchung ohne Ende zählt nicht
                buchung(13L, LocalDateTime.of(2025, 6, 2, 16, 0), null, BuchungsTyp.ARBEIT));
        stubbe(List.of(), buchungen, List.of(), jeTag(new BigDecimal("8.00")), jeTag(BigDecimal.ZERO));

        KalenderTage.Monat monat = kalenderTage.fuer(MITARBEITER_ID, JUNI_2025);

        assertThat(tag(monat, 2)).containsEntry("istStunden", new BigDecimal("8.33"));
        assertThat(buchungenAm(monat, 2)).extracting(b -> b.get("id")).containsExactly(10L, 11L, 12L, 13L);
        assertThat(buchungenAm(monat, 2).get(1)).containsEntry("typ", "PAUSE").containsEntry("projektName", "Pause");
        assertThat(buchungenAm(monat, 2).get(0)).containsEntry("startZeit", "07:00")
                .containsEntry("dauerMinuten", 300L)
                .containsEntry("mitarbeiterName", "Max Mustermann");
    }

    @Test
    void buchungenAusserhalbDesMonatsWerdenNichtAngezeigt() {
        List<Zeitbuchung> buchungen = List.of(
                buchung(20L, LocalDateTime.of(2025, 7, 1, 7, 0), LocalDateTime.of(2025, 7, 1, 9, 0), BuchungsTyp.ARBEIT),
                buchung(21L, LocalDateTime.of(2025, 6, 30, 7, 0), LocalDateTime.of(2025, 6, 30, 9, 0), BuchungsTyp.ARBEIT),
                buchung(22L, null, null, BuchungsTyp.ARBEIT));
        stubbe(List.of(), buchungen, List.of(), jeTag(new BigDecimal("8.00")), jeTag(BigDecimal.ZERO));

        KalenderTage.Monat monat = kalenderTage.fuer(MITARBEITER_ID, JUNI_2025);

        List<Object> angezeigteIds = monat.tage().stream()
                .flatMap(t -> ((List<?>) t.get("buchungen")).stream())
                .<Object>map(b -> ((Map<?, ?>) b).get("id"))
                .toList();
        assertThat(angezeigteIds).containsExactly(21L);
        assertThat(tag(monat, 30)).containsEntry("istStunden", new BigDecimal("2.00"));
    }

    @Test
    void abwesenheitenErscheinenAlsVirtuelleEintraegeUndZaehlenNurMitIstGutschrift() {
        List<Abwesenheit> abwesenheiten = List.of(
                abwesenheit(42L, LocalDate.of(2025, 6, 2), AbwesenheitsTyp.KRANKHEIT, "5.00"),
                abwesenheit(43L, LocalDate.of(2025, 6, 3), AbwesenheitsTyp.ZEITAUSGLEICH, "8.00"),
                abwesenheit(44L, LocalDate.of(2025, 6, 4), AbwesenheitsTyp.URLAUB, null));
        List<Zeitbuchung> buchungen = List.of(
                buchung(30L, LocalDateTime.of(2025, 6, 2, 7, 0), LocalDateTime.of(2025, 6, 2, 10, 0), BuchungsTyp.ARBEIT));
        stubbe(List.of(), buchungen, abwesenheiten, jeTag(new BigDecimal("8.00")), jeTag(BigDecimal.ZERO));

        KalenderTage.Monat monat = kalenderTage.fuer(MITARBEITER_ID, JUNI_2025);

        // 3 h gearbeitet + 5 h Krankheit; die virtuelle Abwesenheit zählt nicht doppelt.
        assertThat(tag(monat, 2)).containsEntry("istStunden", new BigDecimal("8.00"));
        Map<String, Object> krank = buchungenAm(monat, 2).get(1);
        assertThat(krank.keySet()).containsExactly("id", "abwesenheitId", "projektId", "projektName", "arbeitsgangId",
                "arbeitsgangName", "startZeit", "endeZeit", "dauerMinuten", "dauerFormatiert", "notiz", "typ");
        assertThat(krank).containsEntry("id", -42L).containsEntry("abwesenheitId", 42L)
                .containsEntry("projektId", null).containsEntry("projektName", "KRANKHEIT")
                .containsEntry("arbeitsgangId", null).containsEntry("arbeitsgangName", "")
                .containsEntry("startZeit", "08:00:00").containsEntry("endeZeit", null)
                .containsEntry("dauerMinuten", 300L).containsEntry("dauerFormatiert", "5.00h")
                .containsEntry("notiz", "Notiz KRANKHEIT").containsEntry("typ", "KRANKHEIT");
        // Zeitausgleich baut Überstunden ab: angezeigt, aber kein Ist.
        assertThat(tag(monat, 3)).containsEntry("istStunden", BigDecimal.ZERO);
        assertThat(buchungenAm(monat, 3)).singleElement().satisfies(z -> assertThat(z).containsEntry("typ", "ZEITAUSGLEICH"));
        // Ohne Stundenangabe: kein Ist, keine Dauer.
        assertThat(tag(monat, 4)).containsEntry("istStunden", BigDecimal.ZERO);
        assertThat(buchungenAm(monat, 4)).singleElement().satisfies(u -> assertThat(u)
                .containsEntry("dauerMinuten", null).containsEntry("dauerFormatiert", null));
    }

    @Test
    void fragtSollUndGutschriftEinmalFuerDenGanzenMonat() {
        stubbe(List.of(), List.of(), List.of(), jeTag(new BigDecimal("8.00")), jeTag(BigDecimal.ZERO));

        kalenderTage.fuer(MITARBEITER_ID, JUNI_2025);

        verify(tagesSollService).arbeitsSollJeTag(MITARBEITER_ID, ERSTER, LETZTER);
        verify(tagesSollService).feiertagsGutschriftJeTag(MITARBEITER_ID, ERSTER, LETZTER);
    }
}
