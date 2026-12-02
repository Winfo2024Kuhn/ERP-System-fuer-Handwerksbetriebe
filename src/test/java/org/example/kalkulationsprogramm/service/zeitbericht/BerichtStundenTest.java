package org.example.kalkulationsprogramm.service.zeitbericht;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class BerichtStundenTest {

    @Test
    void zweiNachkommastellenOhneRundenAufZehntel() {
        assertThat(BerichtStunden.text(new BigDecimal("8.88"))).isEqualTo("8,88");
        assertThat(BerichtStunden.text(new BigDecimal("7"))).isEqualTo("7,00");
        assertThat(BerichtStunden.text(new BigDecimal("-7"))).isEqualTo("-7,00");
        assertThat(BerichtStunden.text(new BigDecimal("1234.5"))).isEqualTo("1.234,50");
        assertThat(BerichtStunden.text(new BigDecimal("0.005"))).isEqualTo("0,01");
        assertThat(BerichtStunden.text(null)).isEmpty();
    }

    @Test
    void mitVorzeichenFuerPlusMinusUndStundenkonto() {
        assertThat(BerichtStunden.mitVorzeichen(new BigDecimal("5.95"))).isEqualTo("+5,95");
        assertThat(BerichtStunden.mitVorzeichen(new BigDecimal("-7"))).isEqualTo("-7,00");
        assertThat(BerichtStunden.mitVorzeichen(new BigDecimal("-1234.5"))).isEqualTo("-1.234,50");
        assertThat(BerichtStunden.mitVorzeichen(BigDecimal.ZERO)).isEqualTo("0,00");
        assertThat(BerichtStunden.mitVorzeichen(new BigDecimal("-0.001"))).isEqualTo("0,00");
        assertThat(BerichtStunden.mitVorzeichen(null)).isEmpty();
    }

    @Test
    void leerBeiNullFuerDieTagesliste() {
        assertThat(BerichtStunden.leerBeiNull(BigDecimal.ZERO)).isEmpty();
        assertThat(BerichtStunden.leerBeiNull(null)).isEmpty();
        assertThat(BerichtStunden.leerBeiNull(new BigDecimal("7.5"))).isEqualTo("7,50");
    }

    @Test
    void rundetEingangswerteAufHundertstel() {
        assertThat(BerichtStunden.hundertstel(new BigDecimal("6.666"))).isEqualByComparingTo("6.67");
        assertThat(BerichtStunden.hundertstel(null)).isEqualByComparingTo("0");
        assertThat(BerichtStunden.hundertstel(new BigDecimal("8")).scale()).isEqualTo(2);
    }
}
