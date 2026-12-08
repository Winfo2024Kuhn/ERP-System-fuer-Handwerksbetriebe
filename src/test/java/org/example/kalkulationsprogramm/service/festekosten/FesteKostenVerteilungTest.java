package org.example.kalkulationsprogramm.service.festekosten;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import org.example.kalkulationsprogramm.domain.FesteKostenRhythmus;
import org.junit.jupiter.api.Test;

/** Feste Kosten werden immer gleichmäßig auf die Monate verteilt. */
class FesteKostenVerteilungTest {

    @Test
    void monatlichBleibtDerBetrag() {
        assertThat(FesteKostenVerteilung.betragJeMonat(new BigDecimal("850.00"), FesteKostenRhythmus.MONATLICH))
                .isEqualByComparingTo("850.00");
    }

    @Test
    void vierteljaehrlichDurchDrei() {
        assertThat(FesteKostenVerteilung.betragJeMonat(new BigDecimal("300.00"), FesteKostenRhythmus.VIERTELJAEHRLICH))
                .isEqualByComparingTo("100.00");
    }

    @Test
    void jaehrlichDurchZwoelfAufZweiStellenGerundet() {
        BigDecimal jeMonat = FesteKostenVerteilung.betragJeMonat(new BigDecimal("1000.00"), FesteKostenRhythmus.JAEHRLICH);
        assertThat(jeMonat).isEqualByComparingTo("83.33");
        assertThat(jeMonat.scale()).isEqualTo(2);
    }

    @Test
    void giltNurZwischenBeginnUndEnde() {
        LocalDate ab = LocalDate.of(2026, 3, 1);
        LocalDate bis = LocalDate.of(2026, 6, 1);
        assertThat(FesteKostenVerteilung.giltIm(YearMonth.of(2026, 2), ab, bis)).isFalse();
        assertThat(FesteKostenVerteilung.giltIm(YearMonth.of(2026, 3), ab, bis)).isTrue();
        assertThat(FesteKostenVerteilung.giltIm(YearMonth.of(2026, 6), ab, bis)).isTrue();
        assertThat(FesteKostenVerteilung.giltIm(YearMonth.of(2026, 7), ab, bis)).isFalse();
    }

    @Test
    void ohneEndeGiltSieFuerImmer() {
        assertThat(FesteKostenVerteilung.giltIm(YearMonth.of(2099, 12), LocalDate.of(2026, 1, 1), null)).isTrue();
    }

    @Test
    void ohneBeginnGiltSieNie() {
        assertThat(FesteKostenVerteilung.giltIm(YearMonth.of(2026, 1), null, null)).isFalse();
    }

    @Test
    void leererBetragOderRhythmusIstNull() {
        assertThat(FesteKostenVerteilung.betragJeMonat(null, FesteKostenRhythmus.MONATLICH)).isEqualByComparingTo("0");
        assertThat(FesteKostenVerteilung.betragJeMonat(BigDecimal.TEN, null)).isEqualByComparingTo("0");
    }
}
