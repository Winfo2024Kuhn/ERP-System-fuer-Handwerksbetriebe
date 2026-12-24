package org.example.kalkulationsprogramm.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MwstSatzTest {

    @ParameterizedTest
    @CsvSource({"0.19,19", "0.1900,19", "0.07,7", "0.107,10.7", "0.9999,99.99", "0,0", "0.00,0", "-19,-19", "1,1", "7,7", "19.00,19",
            "10.7,10.7"})
    void alsProzent(String satz, String prozent) {
        assertThat(MwstSatz.alsProzent(new BigDecimal(satz))).isEqualByComparingTo(prozent);
    }

    @ParameterizedTest
    @CsvSource({"19,0.19", "19.00,0.19", "7,0.07", "10.7,0.107", "1,0.01", "0,0", "0.19,0.19", "0.0700,0.07",
            // Unsinniger Wert, aber er muss in numeric(5,4) passen: Vorzeichen bleibt
            "-19,-0.19", "-1,-0.01", "-0.19,-0.19"})
    void alsAnteil(String satz, String anteil) {
        assertThat(MwstSatz.alsAnteil(new BigDecimal(satz))).isEqualByComparingTo(anteil);
    }

    @Test
    void ohneSatzBleibtOhneSatz() {
        assertThat(MwstSatz.alsProzent(null)).isNull();
        assertThat(MwstSatz.alsAnteil(null)).isNull();
        assertThat(MwstSatz.istBekannterProzentsatz(null)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"0,true", "7.00,true", "19,true", "0.19,false", "16,false", "10.7,false"})
    void bekannterProzentsatz(String prozent, boolean bekannt) {
        assertThat(MwstSatz.istBekannterProzentsatz(new BigDecimal(prozent))).isEqualTo(bekannt);
    }
}
