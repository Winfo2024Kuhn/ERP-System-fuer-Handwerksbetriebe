package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzQuelle;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.example.kalkulationsprogramm.repository.BgBescheidWerte;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.SvSatzRepository;
import org.example.kalkulationsprogramm.service.bgbescheid.BgSatzRegelLader;
import org.junit.jupiter.api.Test;

/** Sätze eines Jahres: SV zum 1. Januar, BG-Satz und – falls vorhanden – Beitrag laut Bescheid, eine Abfrage. */
class LohnnebenkostenSaetzeLaderTest {

    @Test
    void bescheidDesJahresKommtMitSatzUndBeitrag() {
        BgBeitragsbescheidRepository bescheide = mock(BgBeitragsbescheidRepository.class);
        FirmeninformationRepository firmen = mock(FirmeninformationRepository.class);
        when(firmen.findById(1L)).thenReturn(Optional.of(new Firmeninformation()));
        when(bescheide.alleWerte()).thenReturn(List.of(
                new BgBescheidWerte(2025, new BigDecimal("3786.00"), new BigDecimal("176900.00"))));
        LohnnebenkostenSaetzeLader lader = new LohnnebenkostenSaetzeLader(mock(SvSatzRepository.class),
                new BgSatzRegelLader(bescheide, firmen));

        LohnnebenkostenSaetze mitBescheid = lader.fuerJahr(2025);
        LohnnebenkostenSaetze ohneBescheid = lader.fuerJahr(2026);

        assertThat(mitBescheid.bg().quelle()).isEqualTo(BgSatzQuelle.BESCHEID);
        assertThat(mitBescheid.bgBeitragLautBescheid()).isEqualByComparingTo("3786.00");
        assertThat(ohneBescheid.bg().bescheidJahr()).isEqualTo(2025);
        assertThat(ohneBescheid.bgBeitragLautBescheid()).isNull();
        verify(bescheide, times(2)).alleWerte();
    }
}
