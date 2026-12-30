package org.example.kalkulationsprogramm.service.organigramm.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.Color;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FarbkontrastTest {

    @Test
    void bekannteWerte() {
        assertThat(Farbkontrast.verhaeltnis(Color.BLACK, Color.WHITE)).isEqualTo(21, within(0.01));
        assertThat(Farbkontrast.verhaeltnis(Color.WHITE, Color.WHITE)).isEqualTo(1, within(0.01));
        assertThat(Farbkontrast.verhaeltnis(new Color(0x767676), Color.WHITE)).isEqualTo(4.54, within(0.01));
    }

    @Test
    @DisplayName("Weiß auf dunkler, dunkel auf heller Firmenfarbe")
    void hellOderDunkel() {
        assertThat(Farbkontrast.schriftAuf(new Color(0x500010))).isEqualTo(Color.WHITE);
        assertThat(Farbkontrast.schriftAuf(new Color(0xFACC15))).isNotEqualTo(Color.WHITE);
    }

    @Test
    @DisplayName("Jede Firmenfarbe bekommt mindestens 4,5 : 1")
    void immerLesbar() {
        for (int r = 0; r <= 255; r += 15) {
            for (int g = 0; g <= 255; g += 15) {
                for (int b = 0; b <= 255; b += 15) {
                    Color flaeche = new Color(r, g, b);
                    assertThat(Farbkontrast.verhaeltnis(Farbkontrast.schriftAuf(flaeche), flaeche)).as(flaeche.toString())
                            .isGreaterThanOrEqualTo(4.5);
                }
            }
        }
    }
}
