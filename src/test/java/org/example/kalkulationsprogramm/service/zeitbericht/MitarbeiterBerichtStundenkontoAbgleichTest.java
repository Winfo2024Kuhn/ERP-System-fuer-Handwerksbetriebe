package org.example.kalkulationsprogramm.service.zeitbericht;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.KorrekturTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.domain.ZeitkontoKorrektur;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.example.kalkulationsprogramm.repository.MonatsabschlussAuditRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.repository.ZeitkontoKorrekturRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.MonatsabschlussBerechtigungService;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.UrlaubskontoService;
import org.example.kalkulationsprogramm.service.UrlaubstageRechner;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Bericht und Stundenkonto der Zeiterfassung rechnen über dieselben Daten: Bei offenen Monaten ist „Stand am
 * Ende“ des Berichts exakt {@link MonatsSaldoService#berechneGesamtsaldo} am letzten Tag, „Stand am Vortag“ exakt
 * der Gesamtsaldo am Vortag – auch mit Zeitausgleich, Urlaub, Korrektur und Soll mit krummen Werten.
 */
class MitarbeiterBerichtStundenkontoAbgleichTest {

    private static final long ID = 1L;
    private static final LocalDate EINTRITT = LocalDate.of(2026, 10, 1);

    private final ZeitbuchungRepository buchungen = mock(ZeitbuchungRepository.class);
    private final AbwesenheitRepository abwesenheiten = mock(AbwesenheitRepository.class);
    private final ZeitkontoKorrekturRepository korrekturen = mock(ZeitkontoKorrekturRepository.class);
    private final MitarbeiterRepository mitarbeiterRepository = mock(MitarbeiterRepository.class);
    private final MonatsSaldoRepository saldoRepository = mock(MonatsSaldoRepository.class);
    private final TagesSollService tagesSoll = mock(TagesSollService.class);
    private final FeiertagService feiertage = mock(FeiertagService.class);

    private final List<Zeitbuchung> alleBuchungen = List.of(
            buchung(LocalDate.of(2026, 10, 5), "9.95"), buchung(LocalDate.of(2026, 10, 6), "9.95"),
            buchung(LocalDate.of(2026, 10, 7), "6.33"), buchung(LocalDate.of(2026, 10, 2), "8.17"),
            buchung(LocalDate.of(2026, 10, 14), "7.42"));
    private final List<Abwesenheit> alleAbwesenheiten = List.of(
            abwesenheit(LocalDate.of(2026, 10, 8), AbwesenheitsTyp.URLAUB),
            abwesenheit(LocalDate.of(2026, 10, 9), AbwesenheitsTyp.ZEITAUSGLEICH),
            abwesenheit(LocalDate.of(2026, 10, 13), AbwesenheitsTyp.KRANKHEIT));
    private final List<ZeitkontoKorrektur> alleKorrekturen = List.of(
            korrektur(LocalDate.of(2026, 10, 12), KorrekturTyp.STUNDEN, "1.50"),
            korrektur(LocalDate.of(2026, 10, 2), KorrekturTyp.STUNDEN, "-0.25"),
            korrektur(LocalDate.of(2026, 10, 10), KorrekturTyp.URLAUB, "2"));

    @Test
    void standAmEndeIstExaktDerGesamtsaldoDerZeiterfassung() {
        stubDaten();
        MonatsSaldoService saldo = new MonatsSaldoService(saldoRepository, buchungen, abwesenheiten, korrekturen,
                mitarbeiterRepository, mock(ZeitkontoService.class), tagesSoll, mock(EntityManager.class),
                mock(MonatsabschlussAuditRepository.class), mock(MonatsabschlussBerechtigungService.class));
        var bericht = new MitarbeiterBerichtService(mitarbeiterRepository, feiertage,
                new MitarbeiterBerichtTage(buchungen, abwesenheiten, tagesSoll, new UrlaubstageRechner()),
                new MitarbeiterBerichtStundenkonto(saldo, korrekturen), mock(UrlaubskontoService.class),
                Clock.fixed(Instant.parse("2026-12-01T09:00:00Z"), ZoneId.of("Europe/Berlin")));
        LocalDate von = LocalDate.of(2026, 10, 5);
        LocalDate bis = LocalDate.of(2026, 10, 16);

        var konto = bericht.erstelle(List.of(ID), von, bis).daten().get(0).stundenkonto();

        assertThat(konto.standVorher()).isEqualByComparingTo(saldo.berechneGesamtsaldo(ID, von.minusDays(1)));
        assertThat(konto.stand()).isEqualByComparingTo(saldo.berechneGesamtsaldo(ID, bis));
        assertThat(konto.korrekturen()).isEqualByComparingTo("1.50");
    }

    private void stubDaten() {
        Mitarbeiter max = new Mitarbeiter();
        max.setId(ID);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        max.setEintrittsdatum(EINTRITT);
        when(mitarbeiterRepository.findById(ID)).thenReturn(Optional.of(max));
        when(saldoRepository.findByMitarbeiterIdAndJahrAndMonat(eq(ID), anyInt(), anyInt())).thenReturn(Optional.empty());
        when(feiertage.getFeiertageZwischen(any(), any())).thenReturn(List.of());
        when(buchungen.findByMitarbeiterIdAndStartZeitBetween(eq(ID), any(), any())).thenAnswer(i -> {
            LocalDateTime von = i.getArgument(1);
            LocalDateTime bis = i.getArgument(2);
            return alleBuchungen.stream()
                    .filter(b -> !b.getStartZeit().isBefore(von) && !b.getStartZeit().isAfter(bis)).toList();
        });
        when(abwesenheiten.findByMitarbeiterIdAndDatumBetween(eq(ID), any(), any())).thenAnswer(i ->
                alleAbwesenheiten.stream().filter(a -> zwischen(a.getDatum(), i.getArgument(1), i.getArgument(2)))
                        .toList());
        when(abwesenheiten.sumIstGutschriftStunden(eq(ID), any(), any())).thenAnswer(i ->
                alleAbwesenheiten.stream().filter(a -> zwischen(a.getDatum(), i.getArgument(1), i.getArgument(2)))
                        .filter(a -> a.getTyp().zaehltInsIst())
                        .map(Abwesenheit::getStunden).reduce(BigDecimal.ZERO, BigDecimal::add));
        when(korrekturen.findByMitarbeiterIdAndDatumBetween(eq(ID), any(), any())).thenAnswer(i ->
                alleKorrekturen.stream().filter(k -> zwischen(k.getDatum(), i.getArgument(1), i.getArgument(2)))
                        .toList());
        when(tagesSoll.periodenSollJeTag(eq(ID), any(), any())).thenAnswer(i -> soll(i.getArgument(1), i.getArgument(2)));
        when(tagesSoll.arbeitsSollJeTag(eq(ID), any(), any())).thenAnswer(i -> soll(i.getArgument(1), i.getArgument(2)));
        when(tagesSoll.periodenSollSumme(eq(ID), any(), any())).thenAnswer(i ->
                soll(i.getArgument(1), i.getArgument(2)).values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        when(tagesSoll.feiertagsGutschriftJeTag(eq(ID), any(), any())).thenReturn(Map.of());
        when(tagesSoll.feiertagsGutschriftSumme(eq(ID), any(), any())).thenReturn(BigDecimal.ZERO);
    }

    /** Soll Mo–Fr 7,80 Std. (39-Stunden-Woche), am Wochenende 0. */
    private static Map<LocalDate, BigDecimal> soll(LocalDate von, LocalDate bis) {
        Map<LocalDate, BigDecimal> soll = new LinkedHashMap<>();
        for (LocalDate d = von; !d.isAfter(bis); d = d.plusDays(1)) {
            soll.put(d, d.getDayOfWeek().getValue() <= 5 ? new BigDecimal("7.80") : BigDecimal.ZERO);
        }
        return soll;
    }

    private static boolean zwischen(LocalDate datum, LocalDate von, LocalDate bis) {
        return !datum.isBefore(von) && !datum.isAfter(bis);
    }

    private static Zeitbuchung buchung(LocalDate tag, String stunden) {
        Zeitbuchung b = new Zeitbuchung();
        b.setStartZeit(tag.atTime(7, 0));
        b.setTyp(BuchungsTyp.ARBEIT);
        b.setAnzahlInStunden(new BigDecimal(stunden));
        return b;
    }

    private static Abwesenheit abwesenheit(LocalDate tag, AbwesenheitsTyp typ) {
        Abwesenheit a = new Abwesenheit();
        a.setDatum(tag);
        a.setTyp(typ);
        a.setStunden(new BigDecimal("7.80"));
        return a;
    }

    private static ZeitkontoKorrektur korrektur(LocalDate tag, KorrekturTyp typ, String wert) {
        ZeitkontoKorrektur k = new ZeitkontoKorrektur();
        k.setDatum(tag);
        k.setTyp(typ);
        k.setStunden(new BigDecimal(wert));
        k.setStorniert(false);
        return k;
    }
}
