package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.repository.ZeitkontoKorrekturRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Stundenkonto am Stichtag: Startpunkt, Geschäftsführer, angebrochene und volle Monate, festgeschriebene Monate.
 * Dummy-Daten: Max Mustermann, ID 1.
 */
@ExtendWith(MockitoExtension.class)
class GesamtsaldoRechnerTest {

    private static final long ID = 1L;

    @Mock MitarbeiterRepository mitarbeiterRepository;
    @Mock ZeitbuchungRepository zeitbuchungRepository;
    @Mock MonatsSaldoRepository monatsSaldoRepository;
    @Mock AbwesenheitRepository abwesenheitRepository;
    @Mock ZeitkontoKorrekturRepository korrekturRepository;
    @Mock ZeitkontoService zeitkontoService;
    @Mock TagesSollService tagesSollService;

    private GesamtsaldoRechner rechner;
    private Mitarbeiter max;

    @BeforeEach
    void setUp() {
        MonatsSaldoBerechnung berechnung = new MonatsSaldoBerechnung(zeitbuchungRepository, abwesenheitRepository,
                korrekturRepository, zeitkontoService, tagesSollService);
        rechner = new GesamtsaldoRechner(mitarbeiterRepository, zeitbuchungRepository, monatsSaldoRepository,
                berechnung, tagesSollService);
        max = new Mitarbeiter();
        max.setId(ID);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        lenient().when(mitarbeiterRepository.findById(ID)).thenReturn(Optional.of(max));
        lenient().when(tagesSollService.feiertagsGutschriftSumme(eq(ID), any(), any())).thenReturn(BigDecimal.ZERO);
        lenient().when(monatsSaldoRepository.findByMitarbeiterIdAndJahrAndMonat(eq(ID), anyInt(), anyInt()))
                .thenReturn(Optional.empty());
    }

    private static Zeitbuchung arbeit(LocalDate tag, String stunden) {
        Zeitbuchung b = new Zeitbuchung();
        b.setStartZeit(tag.atTime(7, 0));
        b.setTyp(BuchungsTyp.ARBEIT);
        b.setAnzahlInStunden(new BigDecimal(stunden));
        return b;
    }

    private static MonatsSaldo saldo(String ist, String soll, boolean festgeschrieben, boolean gueltig) {
        MonatsSaldo s = new MonatsSaldo();
        s.setIstStunden(new BigDecimal(ist));
        s.setSollStunden(new BigDecimal(soll));
        s.setFestgeschrieben(festgeschrieben);
        s.setGueltig(gueltig);
        return s;
    }

    @Test
    @DisplayName("Ohne ID, ohne Stichtag, unbekannt oder Geschäftsführer: 0 ohne weitere Abfragen")
    void nullFaelle() {
        assertThat(rechner.berechneGesamtsaldo(null, LocalDate.of(2026, 10, 1))).isEqualByComparingTo("0");
        assertThat(rechner.berechneGesamtsaldo(ID, null)).isEqualByComparingTo("0");
        when(mitarbeiterRepository.findById(2L)).thenReturn(Optional.empty());
        assertThat(rechner.berechneGesamtsaldo(2L, LocalDate.of(2026, 10, 1))).isEqualByComparingTo("0");
        max.setIstGeschaeftsfuehrer(true);
        assertThat(rechner.berechneGesamtsaldo(ID, LocalDate.of(2026, 10, 1))).isEqualByComparingTo("0");
        verifyNoInteractions(zeitbuchungRepository, monatsSaldoRepository, zeitkontoService);
    }

    @Test
    @DisplayName("Stichtag vor dem Eintritt: 0")
    void vorEintritt() {
        max.setEintrittsdatum(LocalDate.of(2026, 10, 15));
        assertThat(rechner.berechneGesamtsaldo(ID, LocalDate.of(2026, 10, 14))).isEqualByComparingTo("0");
        verifyNoInteractions(monatsSaldoRepository);
    }

    @Test
    @DisplayName("Eintritt und Stichtag mitten im Monat: tagesgenaues Ist und Perioden-Soll")
    void angebrochenerMonat() {
        max.setEintrittsdatum(LocalDate.of(2026, 10, 5));
        LocalDate bis = LocalDate.of(2026, 10, 16);
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(ID,
                LocalDate.of(2026, 10, 5).atStartOfDay(), bis.atTime(23, 59, 59)))
                .thenReturn(List.of(arbeit(LocalDate.of(2026, 10, 6), "9.95"), arbeit(LocalDate.of(2026, 10, 7), "6.33")));
        when(abwesenheitRepository.sumIstGutschriftStunden(ID, LocalDate.of(2026, 10, 5), bis)).thenReturn(new BigDecimal("8"));
        when(tagesSollService.periodenSollSumme(ID, LocalDate.of(2026, 10, 5), bis)).thenReturn(new BigDecimal("80"));

        assertThat(rechner.berechneGesamtsaldo(ID, bis)).isEqualByComparingTo("-55.72");
        verifyNoInteractions(zeitkontoService);
    }

    @Test
    @DisplayName("Ohne Eintritt startet das Konto mit der ersten Buchung; volle Monate aus gültigem Cache oder frisch gerechnet")
    void volleMonateAusCacheOderFrisch() {
        when(zeitbuchungRepository.findFirstByMitarbeiterIdOrderByStartZeitAsc(ID))
                .thenReturn(Optional.of(arbeit(LocalDate.of(2026, 9, 1), "1")));
        when(monatsSaldoRepository.findByMitarbeiterIdAndJahrAndMonat(ID, 2026, 9))
                .thenReturn(Optional.of(saldo("170", "168", false, true)));
        when(zeitkontoService.berechneSollstundenFuerMonat(ID, 2026, 10)).thenReturn(new BigDecimal("176"));
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(eq(ID), eq(LocalDateTime.of(2026, 10, 1, 0, 0)), any()))
                .thenReturn(List.of(arbeit(LocalDate.of(2026, 10, 2), "180")));

        assertThat(rechner.berechneGesamtsaldo(ID, LocalDate.of(2026, 10, 31))).isEqualByComparingTo("6");
        verify(monatsSaldoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Festgeschriebener angebrochener Monat zählt mit seinem eingefrorenen Stand")
    void festgeschriebenerAngebrochenerMonat() {
        max.setEintrittsdatum(LocalDate.of(2026, 10, 1));
        when(monatsSaldoRepository.findByMitarbeiterIdAndJahrAndMonat(ID, 2026, 10))
                .thenReturn(Optional.of(saldo("100", "90", true, true)));

        assertThat(rechner.berechneGesamtsaldo(ID, LocalDate.of(2026, 10, 10))).isEqualByComparingTo("10");
        verify(zeitbuchungRepository, never()).findByMitarbeiterIdAndStartZeitBetween(anyLong(), any(), any());
        verifyNoInteractions(zeitkontoService);
    }
}
