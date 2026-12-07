package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.KorrekturTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.domain.ZeitkontoKorrektur;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.repository.ZeitkontoKorrekturRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.GesamtsaldoRechner;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.service.UrlaubskontoService;
import org.example.kalkulationsprogramm.service.UrlaubstageRechner;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MitarbeiterBerichtServiceTest {

    @Mock MitarbeiterRepository mitarbeiterRepository;
    @Mock ZeitbuchungRepository zeitbuchungRepository;
    @Mock AbwesenheitRepository abwesenheitRepository;
    @Mock FeiertagService feiertagService;
    @Mock TagesSollService tagesSollService;
    @Mock GesamtsaldoRechner gesamtsaldoRechner;
    @Mock ZeitkontoKorrekturRepository korrekturRepository;
    @Mock UrlaubskontoService urlaubskontoService;
    MitarbeiterBerichtService service;

    /** „Heute“ ist im Test der 01.12.2026 (Europe/Berlin). */
    private static final Clock HEUTE_1_DEZEMBER = clock("2026-12-01T09:00:00Z");

    private static final LocalDate MO = LocalDate.of(2026, 10, 5);
    private static final LocalDate DI = MO.plusDays(1);
    private static final LocalDate MI = MO.plusDays(2);

    @BeforeEach
    void setUp() {
        service = mitUhr(HEUTE_1_DEZEMBER);
    }

    @Test
    void rechnetTagFuerTagUndSummiert() {
        Mitarbeiter max = max();
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(max));
        when(feiertagService.getFeiertageZwischen(MO, MI)).thenReturn(List.of(feiertag(MI, "Musterfeiertag")));
        when(tagesSollService.periodenSollJeTag(1L, MO, MI)).thenReturn(Map.of(MO, d("8"), DI, d("8"), MI, d("8")));
        when(tagesSollService.feiertagsGutschriftJeTag(1L, MO, MI)).thenReturn(Map.of(MO, d("0"), DI, d("0"), MI, d("8")));
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(any(), any(), any())).thenReturn(List.of(
                buchung(MO, 7, 0, 12, 0, BuchungsTyp.ARBEIT),
                buchung(MO, 12, 0, 12, 30, BuchungsTyp.PAUSE),
                buchung(MO, 12, 30, 17, 15, BuchungsTyp.ARBEIT),
                buchung(MO, 17, 15, 17, 35, BuchungsTyp.ARBEIT),
                buchung(MO, 18, 0, -1, -1, BuchungsTyp.ARBEIT)));
        when(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(1L, MO, MI))
                .thenReturn(List.of(abwesenheit(DI, AbwesenheitsTyp.URLAUB, "8")));
        when(tagesSollService.arbeitsSollJeTag(1L, DI, DI)).thenReturn(Map.of(DI, d("8")));
        when(gesamtsaldoRechner.berechneGesamtsaldo(1L, MO.minusDays(1))).thenReturn(d("2.5"));
        Urlaubskonto konto = new Urlaubskonto(2026, d("30"), d("2"), false, null, d("0"), d("0"), d("10"), d("3"),
                d("0"), d("19"));
        when(urlaubskontoService.berechne(max, 2026)).thenReturn(konto);

        MitarbeiterBerichte ergebnis = service.erstelle(List.of(1L), MO, MI);
        MitarbeiterBerichtDaten bericht = ergebnis.daten().get(0);

        assertThat(bericht.name()).isEqualTo("Max Mustermann");
        assertThat(bericht.tage()).hasSize(3);
        Tag montag = bericht.tage().get(0);
        // je Buchung auf Hundertstel wie anzahl_in_stunden: 5,00 + 4,75 + 0,33 (20 Minuten)
        assertThat(montag.arbeit()).isEqualByComparingTo("10.08");
        assertThat(montag.differenz()).isEqualByComparingTo("2.08");
        assertThat(montag.urlaubTage()).isEqualByComparingTo("0");
        assertThat(montag.art()).isNull();
        Tag dienstag = bericht.tage().get(1);
        assertThat(dienstag.art()).isEqualTo(Abwesenheitsart.URLAUB);
        assertThat(dienstag.gutschrift()).isEqualByComparingTo("8");
        assertThat(dienstag.urlaubTage()).isEqualByComparingTo("1");
        assertThat(dienstag.differenz()).isEqualByComparingTo("0");
        Tag mittwoch = bericht.tage().get(2);
        assertThat(mittwoch.feiertag()).isEqualTo("Musterfeiertag");
        assertThat(mittwoch.art()).isEqualTo(Abwesenheitsart.FEIERTAG);
        assertThat(mittwoch.ist()).isEqualByComparingTo("8");

        var summen = bericht.summen();
        assertThat(summen.soll()).isEqualByComparingTo("24");
        // Urlaub in Tagen (Anzeige), Ist rechnet weiter mit den 8 Urlaubsstunden.
        assertThat(summen.urlaubTage()).isEqualByComparingTo("1");
        assertThat(summen.ist()).isEqualByComparingTo("26.08");
        assertThat(summen.krankTage()).isEqualByComparingTo("0");
        assertThat(summen.feiertagTage()).isEqualByComparingTo("1");
        assertThat(summen.differenz()).isEqualByComparingTo("2.08");
        summenSindDieSummeDerTage(bericht);

        var stundenkonto = bericht.stundenkonto();
        assertThat(stundenkonto.standVorherAm()).isEqualTo(MO.minusDays(1));
        assertThat(stundenkonto.standVorher()).isEqualByComparingTo("2.5");
        assertThat(stundenkonto.plusMinus()).isEqualByComparingTo(summen.differenz());
        assertThat(stundenkonto.korrekturen()).isEqualByComparingTo("0");
        assertThat(stundenkonto.standAm()).isEqualTo(MI);
        assertThat(stundenkonto.stand()).isEqualByComparingTo("4.58");
        assertThat(bericht.urlaub().verbleibend()).isEqualByComparingTo("19");
        assertThat(bericht.urlaubVorher()).isEqualTo(MitarbeiterBerichtDaten.UrlaubVorher.KEINER);
        assertThat(ergebnis.bis()).isEqualTo(MI);
        assertThat(ergebnis.dateiname()).isEqualTo("Zeitbericht_2026-10-05_bis_2026-10-07.pdf");
    }

    @Test
    void halberUrlaubstagUndKrankAmSelbenTagZaehlenBeide() {
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(max()));
        when(feiertagService.getFeiertageZwischen(MO, DI)).thenReturn(List.of());
        when(tagesSollService.periodenSollJeTag(1L, MO, DI)).thenReturn(Map.of(MO, d("8"), DI, d("8")));
        when(tagesSollService.feiertagsGutschriftJeTag(1L, MO, DI)).thenReturn(Map.of());
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(any(), any(), any())).thenReturn(List.of());
        when(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(1L, MO, DI)).thenReturn(List.of(
                abwesenheit(MO, AbwesenheitsTyp.KRANKHEIT, "4"), abwesenheit(MO, AbwesenheitsTyp.URLAUB, "4"),
                abwesenheit(DI, AbwesenheitsTyp.FORTBILDUNG, "8")));
        when(tagesSollService.arbeitsSollJeTag(1L, MO, MO)).thenReturn(Map.of(MO, d("8")));

        MitarbeiterBerichtDaten bericht = service.erstelle(List.of(1L), MO, DI).daten().get(0);

        Tag montag = bericht.tage().get(0);
        assertThat(montag.abwesenheiten()).hasSize(2);
        assertThat(montag.art()).isEqualTo(Abwesenheitsart.URLAUB);
        assertThat(montag.urlaubTage()).isEqualByComparingTo("0.5");
        assertThat(montag.ist()).isEqualByComparingTo("8");
        assertThat(bericht.summen().urlaubTage()).isEqualByComparingTo("0.5");
        // Krank/Fortbildung in Tagen nach demselben Prinzip wie Urlaub: höchstens halbes Soll = ½ Tag
        assertThat(bericht.summen().krankTage()).isEqualByComparingTo("0.5");
        assertThat(bericht.summen().fortbildungTage()).isEqualByComparingTo("1");
        assertThat(bericht.summen().differenz()).isEqualByComparingTo("0");
        summenSindDieSummeDerTage(bericht);
    }

    @Test
    void zeitausgleichSchreibtNichtsGutUndBautUeberstundenAb() {
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(max()));
        when(feiertagService.getFeiertageZwischen(MO, MO)).thenReturn(List.of());
        when(tagesSollService.periodenSollJeTag(1L, MO, MO)).thenReturn(Map.of(MO, d("8")));
        when(tagesSollService.feiertagsGutschriftJeTag(1L, MO, MO)).thenReturn(Map.of());
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(any(), any(), any())).thenReturn(List.of());
        when(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(1L, MO, MO))
                .thenReturn(List.of(abwesenheit(MO, AbwesenheitsTyp.ZEITAUSGLEICH, "8")));

        Tag montag = service.erstelle(List.of(1L), MO, MO).daten().get(0).tage().get(0);

        assertThat(montag.art()).isEqualTo(Abwesenheitsart.ZEITAUSGLEICH);
        assertThat(montag.gutschrift()).isEqualByComparingTo("0");
        assertThat(montag.ist()).isEqualByComparingTo("0");
        assertThat(montag.differenz()).isEqualByComparingTo("-8");
    }

    @Test
    void stundenkontoGehtMitKorrekturenExaktAuf() {
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(max()));
        when(feiertagService.getFeiertageZwischen(MO, DI)).thenReturn(List.of());
        when(tagesSollService.periodenSollJeTag(1L, MO, DI)).thenReturn(Map.of(MO, d("7"), DI, d("7")));
        when(tagesSollService.feiertagsGutschriftJeTag(1L, MO, DI)).thenReturn(Map.of());
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(any(), any(), any())).thenReturn(List.of(
                buchung(MO, 7, 0, 16, 57, BuchungsTyp.ARBEIT)));
        when(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(1L, MO, DI)).thenReturn(List.of());
        when(gesamtsaldoRechner.berechneGesamtsaldo(1L, MO.minusDays(1))).thenReturn(d("66.254"));
        when(korrekturRepository.findByMitarbeiterIdAndDatumBetween(1L, MO, DI)).thenReturn(List.of(
                korrektur(DI, KorrekturTyp.STUNDEN, "1.5", false, "Musterfahrt"),
                korrektur(DI, KorrekturTyp.STUNDEN, "100", true, "storniert"),
                korrektur(MO, KorrekturTyp.URLAUB, "2", false, "Mustergrund")));

        var bericht = service.erstelle(List.of(1L), MO, DI).daten().get(0);
        var konto = bericht.stundenkonto();

        // 9:57 Std. = 9,95; Soll 14 → Plus/Minus -4,05
        assertThat(konto.standVorher()).isEqualByComparingTo("66.25");
        assertThat(konto.plusMinus()).isEqualByComparingTo("-4.05");
        assertThat(konto.korrekturen()).isEqualByComparingTo("1.5");
        assertThat(konto.stand()).isEqualByComparingTo("63.70");
        assertThat(konto.stand())
                .isEqualByComparingTo(konto.standVorher().add(konto.plusMinus()).add(konto.korrekturen()));
        // storniert fällt weg, sortiert nach Datum
        assertThat(bericht.korrekturen()).extracting(MitarbeiterBerichtDaten.Korrektur::grund)
                .containsExactly("Mustergrund", "Musterfahrt");
    }

    @Test
    void ueberMehrereMonateZaehltUrlaubUndUrlaubskorrekturenAbJahresbeginn() {
        LocalDate von = LocalDate.of(2026, 10, 30);
        LocalDate bis = LocalDate.of(2026, 11, 2);
        LocalDate maerz = LocalDate.of(2026, 3, 2);
        Mitarbeiter max = max();
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(max));
        when(feiertagService.getFeiertageZwischen(von, bis)).thenReturn(List.of());
        when(tagesSollService.periodenSollJeTag(1L, von, bis)).thenReturn(Map.of());
        when(tagesSollService.feiertagsGutschriftJeTag(1L, von, bis)).thenReturn(Map.of());
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(any(), any(), any())).thenReturn(List.of());
        when(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(1L, von, bis)).thenReturn(List.of());
        when(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(1L, LocalDate.of(2026, 1, 1),
                von.minusDays(1))).thenReturn(List.of(abwesenheit(maerz, AbwesenheitsTyp.URLAUB, "8")));
        when(tagesSollService.arbeitsSollJeTag(1L, maerz, maerz)).thenReturn(Map.of(maerz, d("8")));
        when(korrekturRepository.findByMitarbeiterIdAndDatumBetween(1L, LocalDate.of(2026, 1, 1), bis))
                .thenReturn(List.of(korrektur(LocalDate.of(2026, 1, 5), KorrekturTyp.URLAUB, "17", false, "Übertrag"),
                        korrektur(LocalDate.of(2026, 1, 6), KorrekturTyp.STUNDEN, "5", false, "vorher"),
                        korrektur(LocalDate.of(2026, 11, 2), KorrekturTyp.STUNDEN, "2", false, "im Zeitraum")));

        var bericht = service.erstelle(List.of(1L), von, bis).daten().get(0);

        assertThat(bericht.urlaubVorher().tage()).isEqualByComparingTo("1");
        assertThat(bericht.urlaubVorher().korrekturen()).isEqualByComparingTo("17");
        assertThat(bericht.korrekturen()).extracting(MitarbeiterBerichtDaten.Korrektur::grund)
                .containsExactly("im Zeitraum");
        assertThat(bericht.stundenkonto().korrekturen()).isEqualByComparingTo("2");
        assertThat(bericht.monate()).hasSize(2);
    }

    @Test
    void geschaeftsfuehrerFuehrtKeinStundenkonto() {
        Mitarbeiter chef = max();
        chef.setIstGeschaeftsfuehrer(true);
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(chef));
        when(feiertagService.getFeiertageZwischen(MO, MO)).thenReturn(List.of());
        when(tagesSollService.periodenSollJeTag(1L, MO, MO)).thenReturn(Map.of());
        when(tagesSollService.feiertagsGutschriftJeTag(1L, MO, MO)).thenReturn(Map.of());
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(any(), any(), any())).thenReturn(List.of());
        when(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(1L, MO, MO)).thenReturn(List.of());

        var bericht = service.erstelle(List.of(1L), MO, MO).daten().get(0);

        assertThat(bericht.ohneStundenkonto()).isTrue();
        verifyNoInteractions(gesamtsaldoRechner);
    }

    @Test
    void endeAbHeuteWirdAufGesternGekuerzt() {
        LocalDate von = LocalDate.of(2026, 11, 28);
        LocalDate gestern = LocalDate.of(2026, 11, 30);
        Mitarbeiter max = max();
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(max));
        when(feiertagService.getFeiertageZwischen(von, gestern)).thenReturn(List.of());
        when(tagesSollService.periodenSollJeTag(1L, von, gestern)).thenReturn(Map.of());
        when(tagesSollService.feiertagsGutschriftJeTag(1L, von, gestern)).thenReturn(Map.of());
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(any(), any(), any())).thenReturn(List.of());
        when(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(1L, von, gestern)).thenReturn(List.of());
        when(gesamtsaldoRechner.berechneGesamtsaldo(1L, von.minusDays(1))).thenReturn(d("2"));

        MitarbeiterBerichte ergebnis = service.erstelle(List.of(1L), von, LocalDate.of(2026, 12, 31));

        assertThat(ergebnis.von()).isEqualTo(von);
        assertThat(ergebnis.bis()).isEqualTo(gestern);
        assertThat(ergebnis.dateiname()).isEqualTo("Zeitbericht_2026-11-28_bis_2026-11-30.pdf");
        MitarbeiterBerichtDaten bericht = ergebnis.daten().get(0);
        assertThat(bericht.bis()).isEqualTo(gestern);
        assertThat(bericht.tage()).extracting(Tag::datum).containsExactly(von, von.plusDays(1), gestern);
        assertThat(bericht.stundenkonto().standAm()).isEqualTo(gestern);
        assertThat(bericht.stundenkonto().stand()).isEqualByComparingTo("2");
        verify(korrekturRepository).findByMitarbeiterIdAndDatumBetween(1L, von, gestern);
        verify(urlaubskontoService).berechne(max, 2026);
    }

    @Test
    void urlaubskontoGiltFuerDasJahrDesEffektivenEndes() {
        service = mitUhr(clock("2027-01-01T09:00:00Z"));
        LocalDate von = LocalDate.of(2026, 12, 30);
        LocalDate silvester = LocalDate.of(2026, 12, 31);
        Mitarbeiter max = max();
        when(mitarbeiterRepository.findById(1L)).thenReturn(Optional.of(max));
        when(feiertagService.getFeiertageZwischen(von, silvester)).thenReturn(List.of());
        when(tagesSollService.periodenSollJeTag(1L, von, silvester)).thenReturn(Map.of());
        when(tagesSollService.feiertagsGutschriftJeTag(1L, von, silvester)).thenReturn(Map.of());
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(any(), any(), any())).thenReturn(List.of());
        when(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(1L, von, silvester)).thenReturn(List.of());

        service.erstelle(List.of(1L), von, LocalDate.of(2027, 1, 31));

        verify(urlaubskontoService).berechne(max, 2026);
        verify(gesamtsaldoRechner).berechneGesamtsaldo(1L, von.minusDays(1));
    }

    @Test
    void beginnAbHeuteIst400OhneDatenZuLaden() {
        LocalDate heute = LocalDate.of(2026, 12, 1);

        assertThatThrownBy(() -> service.erstelle(List.of(1L), heute, LocalDate.of(2026, 12, 31)))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).isEqualTo(
                            "Für diesen Zeitraum gibt es noch keine Stunden. Bitte einen Zeitraum bis gestern wählen.");
                });
        verifyNoInteractions(mitarbeiterRepository, zeitbuchungRepository, feiertagService, urlaubskontoService);
    }

    @Test
    void unbekannterMitarbeiterIst404() {
        when(feiertagService.getFeiertageZwischen(MO, MI)).thenReturn(List.of());
        when(mitarbeiterRepository.findById(Long.MAX_VALUE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.erstelle(List.of(Long.MAX_VALUE), MO, MI))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void ohneAuswahlOderMitFalschemZeitraumWirdNichtsGeladen() {
        assertThatThrownBy(() -> service.erstelle(List.of(), MO, MI)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.erstelle(List.of(1L), MI, MO)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(mitarbeiterRepository, zeitbuchungRepository, feiertagService);
    }

    @Test
    void bezeichnungenInHandwerkerSprache() {
        assertThat(Abwesenheitsart.aus(AbwesenheitsTyp.KRANKHEIT).bezeichnung()).isEqualTo("Krank");
        assertThat(Abwesenheitsart.aus(AbwesenheitsTyp.FORTBILDUNG).bezeichnung()).isEqualTo("Fortbildung");
        assertThat(Abwesenheitsart.aus(AbwesenheitsTyp.ZEITAUSGLEICH).bezeichnung()).isEqualTo("Zeitausgleich");
        assertThat(Abwesenheitsart.aus(AbwesenheitsTyp.URLAUB).bezeichnung()).isEqualTo("Urlaub");
        assertThat(Abwesenheitsart.aus(null).bezeichnung()).isEqualTo("Abwesend");
        assertThat(Abwesenheitsart.FEIERTAG.bezeichnung()).isEqualTo("Feiertag");
    }

    /** Die Kacheln oben sind exakt die Summe der gedruckten Tageszeilen. */
    private static void summenSindDieSummeDerTage(MitarbeiterBerichtDaten bericht) {
        var s = bericht.summen();
        assertThat(s.soll()).isEqualByComparingTo(summe(bericht, Tag::soll));
        assertThat(s.arbeit()).isEqualByComparingTo(summe(bericht, Tag::arbeit));
        assertThat(s.ist()).isEqualByComparingTo(summe(bericht, Tag::ist));
        assertThat(s.differenz()).isEqualByComparingTo(summe(bericht, Tag::differenz));
        assertThat(s.feiertagTage()).isEqualByComparingTo(summe(bericht, Tag::feiertagTage));
        assertThat(s.urlaubTage()).isEqualByComparingTo(summe(bericht, Tag::urlaubTage));
    }

    @Test
    void feiertagstageZaehlenHalbeFeiertageAlsHalbenTag() {
        var voll = new Tag(MO, d("8"), d("0"), List.of(), "Allerheiligen", d("8"));
        var halb = new Tag(DI, d("8"), d("4"), List.of(), "Heiligabend", d("4"));
        var wochenende = new Tag(MI, d("0"), d("0"), List.of(), "Ostersonntag", d("0"));
        var krank = new Tag(MI.plusDays(1), d("8"), d("0"),
                List.of(new MitarbeiterBerichtDaten.Abwesend(Abwesenheitsart.KRANK, d("8"), d("1"))), null, d("0"));

        var s = MitarbeiterBerichtDaten.Summen.aus(List.of(voll, halb, wochenende, krank));

        assertThat(s.feiertagTage()).isEqualByComparingTo("1.5");
        assertThat(s.krankTage()).isEqualByComparingTo("1");
        assertThat(s.urlaubTage()).isEqualByComparingTo("0");
    }

    private static BigDecimal summe(MitarbeiterBerichtDaten bericht, Function<Tag, BigDecimal> wert) {
        return bericht.tage().stream().map(wert).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private MitarbeiterBerichtService mitUhr(Clock clock) {
        var tage = new MitarbeiterBerichtTage(zeitbuchungRepository, abwesenheitRepository, tagesSollService,
                new UrlaubstageRechner());
        var stundenkonto = new MitarbeiterBerichtStundenkonto(gesamtsaldoRechner, korrekturRepository);
        return new MitarbeiterBerichtService(mitarbeiterRepository, feiertagService, tage, stundenkonto,
                urlaubskontoService, clock);
    }

    private static Clock clock(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneId.of("Europe/Berlin"));
    }

    private static Mitarbeiter max() {
        Mitarbeiter max = new Mitarbeiter();
        max.setId(1L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        return max;
    }

    private static ZeitkontoKorrektur korrektur(LocalDate datum, KorrekturTyp typ, String wert, boolean storniert,
            String grund) {
        ZeitkontoKorrektur k = new ZeitkontoKorrektur();
        k.setDatum(datum);
        k.setTyp(typ);
        k.setStunden(d(wert));
        k.setStorniert(storniert);
        k.setGrund(grund);
        return k;
    }

    /** Wie beim Speichern einer Buchung: anzahl_in_stunden = Minuten / 60 auf zwei Stellen. */
    private static Zeitbuchung buchung(LocalDate tag, int vonH, int vonM, int bisH, int bisM, BuchungsTyp typ) {
        Zeitbuchung b = new Zeitbuchung();
        b.setStartZeit(LocalDateTime.of(tag, LocalTime.of(vonH, vonM)));
        b.setEndeZeit(bisH < 0 ? null : LocalDateTime.of(tag, LocalTime.of(bisH, bisM)));
        if (b.getEndeZeit() != null) {
            long minuten = Duration.between(b.getStartZeit(), b.getEndeZeit()).toMinutes();
            b.setAnzahlInStunden(BigDecimal.valueOf(minuten).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
        }
        b.setTyp(typ);
        return b;
    }

    private static Abwesenheit abwesenheit(LocalDate tag, AbwesenheitsTyp typ, String stunden) {
        Abwesenheit a = new Abwesenheit();
        a.setDatum(tag);
        a.setTyp(typ);
        a.setStunden(d(stunden));
        return a;
    }

    private static Feiertag feiertag(LocalDate tag, String name) {
        Feiertag f = new Feiertag();
        f.setDatum(tag);
        f.setBezeichnung(name);
        return f;
    }

    private static BigDecimal d(String wert) {
        return new BigDecimal(wert);
    }
}
