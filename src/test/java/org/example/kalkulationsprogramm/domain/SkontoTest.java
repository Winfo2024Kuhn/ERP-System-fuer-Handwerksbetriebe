package org.example.kalkulationsprogramm.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SkontoTest {

    private static final Skonto ZWEI_PROZENT = new Skonto(new BigDecimal("2"), 10);

    @Test
    void rechnetBetragUndFristWieAufDerRechnung() {
        BigDecimal zahlbetrag = new BigDecimal("1190.00");

        assertThat(ZWEI_PROZENT.betrag(zahlbetrag)).isEqualTo("23.80");
        assertThat(ZWEI_PROZENT.betragMitSkonto(zahlbetrag)).isEqualTo("1166.20");
        assertThat(ZWEI_PROZENT.frist(LocalDate.of(2027, 1, 2))).isEqualTo(LocalDate.of(2027, 1, 12));
    }

    @ParameterizedTest
    @CsvSource({ "0.25, 2, 0.01", "0.24, 2, 0.00", "33.33, 2.5, 0.83", "100.50, 3, 3.02" })
    void rundetKaufmaennischAufCent(String zahlbetrag, String prozent, String erwartet) {
        assertThat(new Skonto(new BigDecimal(prozent), 10).betrag(new BigDecimal(zahlbetrag))).isEqualTo(erwartet);
    }

    @Test
    void gleicherProzentsatzIstGleichEgalWieErGeschriebenIst() {
        assertThat(new Skonto(new BigDecimal("2.00"), 10)).isEqualTo(ZWEI_PROZENT);
        assertThat(new Skonto(new BigDecimal("20"), 10).prozent()).hasToString("20");
    }

    @ParameterizedTest
    @CsvSource({ "0.01, 1, true", "20, 365, true", "2.55, 10, true", "0, 10, false", "-2, 10, false", "20.01, 10, false",
            "2.555, 10, false", "2, 0, false", "2, -1, false", "2, 366, false", "1E+999999, 10, false", ", 10, false",
            "2, , false" })
    void prueftDieGrenzen(BigDecimal prozent, Integer tage, boolean gueltig) {
        assertThat(new Skonto(prozent, tage).istGueltig()).isEqualTo(gueltig);
    }

    @Test
    void ohneProzentGibtEsKeinSkonto() {
        assertThat(Skonto.KEINES.istVorhanden()).isFalse();
        assertThat(new Skonto(BigDecimal.ZERO, 10).istVorhanden()).isFalse();
        assertThat(Skonto.KEINES.frist(LocalDate.of(2027, 1, 2))).isNull();
        assertThat(ZWEI_PROZENT.frist(null)).isNull();
    }

    @Test
    void textFuerDenDruck() {
        assertThat(ZWEI_PROZENT.prozentText()).isEqualTo("2 %");
        assertThat(new Skonto(new BigDecimal("2.50"), 8).text()).isEqualTo("2,5 % in 8 Tagen");
        assertThat(new Skonto(new BigDecimal("2"), 1).text()).isEqualTo("2 % in 1 Tag");
        assertThat(Skonto.KEINES.text()).isEqualTo("keines");
    }
}
