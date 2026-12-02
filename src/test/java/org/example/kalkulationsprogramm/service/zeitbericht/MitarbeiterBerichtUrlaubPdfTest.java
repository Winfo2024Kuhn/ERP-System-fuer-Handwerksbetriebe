package org.example.kalkulationsprogramm.service.zeitbericht;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MitarbeiterBerichtUrlaubPdfTest {

    @Test
    void tagesanteilAlsText() {
        assertThat(MitarbeiterBerichtUrlaubPdf.tagesanteil(new BigDecimal("1"))).isEqualTo("1 Tag");
        assertThat(MitarbeiterBerichtUrlaubPdf.tagesanteil(new BigDecimal("1.00"))).isEqualTo("1 Tag");
        assertThat(MitarbeiterBerichtUrlaubPdf.tagesanteil(new BigDecimal("0.5"))).isEqualTo("½ Tag");
        assertThat(MitarbeiterBerichtUrlaubPdf.tagesanteil(new BigDecimal("0.75"))).isEqualTo("0,8 Tage");
        assertThat(MitarbeiterBerichtUrlaubPdf.tagesanteil(new BigDecimal("2"))).isEqualTo("2 Tage");
        assertThat(MitarbeiterBerichtUrlaubPdf.tagesanteil(null)).isEmpty();
        assertThat(MitarbeiterBerichtUrlaubPdf.tagesanteil(BigDecimal.ZERO)).isEmpty();
    }

    @Test
    void tageOhneUnnoetigeNachkommastellen() {
        assertThat(MitarbeiterBerichtUrlaubPdf.tage(new BigDecimal("30.00"))).isEqualTo("30");
        assertThat(MitarbeiterBerichtUrlaubPdf.tage(new BigDecimal("12.5"))).isEqualTo("12,5");
        assertThat(MitarbeiterBerichtUrlaubPdf.tage(null)).isEqualTo("0");
    }

    @Test
    void restZeigtUeberzogenenUrlaub() {
        var ueberzogen = new org.example.kalkulationsprogramm.service.Urlaubskonto(2026, new BigDecimal("30"),
                BigDecimal.ZERO, false, null, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("33"),
                new BigDecimal("2.5"), BigDecimal.ZERO, BigDecimal.ZERO);
        var normal = new org.example.kalkulationsprogramm.service.Urlaubskonto(2026, new BigDecimal("30"),
                BigDecimal.ZERO, false, null, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("13"),
                BigDecimal.ZERO, new BigDecimal("17"), new BigDecimal("34"));

        assertThat(MitarbeiterBerichtUrlaubPdf.rest(ueberzogen)).isEqualTo("0 (überzogen: 5,5 Tage)");
        assertThat(MitarbeiterBerichtUrlaubPdf.rest(normal)).isEqualTo("34");
    }

    @Test
    void korrekturMitVorzeichen() {
        assertThat(MitarbeiterBerichtUrlaubPdf.korrektur(new BigDecimal("17"))).isEqualTo("+17");
        assertThat(MitarbeiterBerichtUrlaubPdf.korrektur(new BigDecimal("-3.5"))).isEqualTo("-3,5");
        assertThat(MitarbeiterBerichtUrlaubPdf.korrektur(new BigDecimal("0.5"))).isEqualTo("+0,5");
        assertThat(MitarbeiterBerichtUrlaubPdf.korrektur(BigDecimal.ZERO)).isEqualTo("0");
        assertThat(MitarbeiterBerichtUrlaubPdf.korrektur(null)).isEqualTo("0");
    }
}
