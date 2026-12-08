package org.example.kalkulationsprogramm.service.zeiterfassung;

import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.ZeitkontoKorrekturService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Charakterisierungstest (Langzeitkrankmeldung, Abschnitt 1 / Task 2), seit #452 an {@link HandyGesamtsaldo}.
 *
 * <p>Testsubjekt ist der Aufrufer von {@code TagesSollService}, nicht {@code TagesSollService} selbst (eigene
 * Testklasse {@code TagesSollServiceTest}). {@code TagesSollService} ist gemockt und liefert bekannte Werte; geprüft
 * wird (a), dass diese Werte unverändert im Ist eines angebrochenen Monats ankommen, und (b), dass
 * {@code feiertagsGutschriftSumme} mit dem richtigen Zeitraum aufgerufen wird – genau dieser Parameter ist bei einer
 * Umstellung die typische Fehlerquelle.
 *
 * <p>Geprüft wird {@code anteiligerMonatIst} direkt: Der Randmonat-Zweig von {@code getSaldo} hängt am echten
 * Kalenderdatum ({@code LocalDate.now()}) und ließe sich nicht unabhängig vom Testtag auf die Fixture-Feiertage
 * legen. Bis #452 lief das per Reflection auf eine private Methode des alten Sammel-Service; jetzt ist sie
 * paketsichtbar.
 *
 * <p>Erwartete Zahlen unverändert: voller Feiertag 8, halber Feiertag 4.00, Feiertag am Wochenende 0.
 *
 * Dummy-Daten (DSGVO): Max Mustermann, ID 1.
 */
@ExtendWith(MockitoExtension.class)
class TagesSollCharakterisierungHandyGesamtsaldoTest {

    @Mock private ZeitbuchungRepository zeitbuchungRepository;
    @Mock private AbwesenheitRepository abwesenheitRepository;
    @Mock private TagesSollService tagesSollService;
    @Mock private ZeitkontoKorrekturService zeitkontoKorrekturService;
    @Mock private MonatsSaldoService monatsSaldoService;

    @InjectMocks private HandyGesamtsaldo gesamtsaldo;

    private static final Long MITARBEITER_ID = 1L;
    private static final LocalDate VOLLER_FEIERTAG = LocalDate.of(2026, 1, 1);
    private static final LocalDate HALBER_FEIERTAG = LocalDate.of(2026, 12, 24);
    private static final LocalDate FEIERTAG_AM_WOCHENENDE = LocalDate.of(2026, 12, 26);

    @BeforeEach
    void setUp() {
        // Keine Buchungen, Abwesenheiten oder Korrekturen im Zeitraum – isoliert die Feiertagsberechnung. Der
        // geprüfte Zeitraum ist der an tagesSollService.feiertagsGutschriftSumme (exakt gestubbt und verifiziert).
        when(zeitkontoKorrekturService.summiereAktiveKorrekturenImZeitraum(eq(MITARBEITER_ID), any(), any()))
                .thenReturn(BigDecimal.ZERO);
    }

    @Test
    void vollerFeiertag_ergibtAchtStunden() {
        when(tagesSollService.feiertagsGutschriftSumme(MITARBEITER_ID, VOLLER_FEIERTAG, VOLLER_FEIERTAG))
                .thenReturn(new BigDecimal("8"));

        BigDecimal result = gesamtsaldo.anteiligerMonatIst(MITARBEITER_ID, VOLLER_FEIERTAG, VOLLER_FEIERTAG);

        assertEquals(0, new BigDecimal("8").compareTo(result));
        verify(tagesSollService).feiertagsGutschriftSumme(MITARBEITER_ID, VOLLER_FEIERTAG, VOLLER_FEIERTAG);
    }

    @Test
    void halberFeiertag_ergibtVierStunden() {
        when(tagesSollService.feiertagsGutschriftSumme(MITARBEITER_ID, HALBER_FEIERTAG, HALBER_FEIERTAG))
                .thenReturn(new BigDecimal("4.00"));

        BigDecimal result = gesamtsaldo.anteiligerMonatIst(MITARBEITER_ID, HALBER_FEIERTAG, HALBER_FEIERTAG);

        assertEquals(0, new BigDecimal("4.00").compareTo(result));
        verify(tagesSollService).feiertagsGutschriftSumme(MITARBEITER_ID, HALBER_FEIERTAG, HALBER_FEIERTAG);
    }

    @Test
    void feiertagAmWochenende_ergibtNull() {
        when(tagesSollService.feiertagsGutschriftSumme(
                MITARBEITER_ID, FEIERTAG_AM_WOCHENENDE, FEIERTAG_AM_WOCHENENDE))
                .thenReturn(BigDecimal.ZERO);

        BigDecimal result = gesamtsaldo.anteiligerMonatIst(
                MITARBEITER_ID, FEIERTAG_AM_WOCHENENDE, FEIERTAG_AM_WOCHENENDE);

        assertEquals(0, BigDecimal.ZERO.compareTo(result));
        verify(tagesSollService).feiertagsGutschriftSumme(
                MITARBEITER_ID, FEIERTAG_AM_WOCHENENDE, FEIERTAG_AM_WOCHENENDE);
    }
}
