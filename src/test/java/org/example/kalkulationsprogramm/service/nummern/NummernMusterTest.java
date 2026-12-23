package org.example.kalkulationsprogramm.service.nummern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class NummernMusterTest {

    private static final LocalDate TAG = LocalDate.of(2026, 3, 7);

    @ParameterizedTest
    @CsvSource({
            "{JJJJ}/{MM}/{NR:5}, 2026/03/00043",
            "{JJ}{MM}-{NR:1}, 2603-43",
            "{JJJJ}-{KN}-{NR}, 2026-1042-43",
            "{JJJJ}/{MM}/{KJ:3}{NR:2}, 2026/03/09643",
            "{KJ}.{NR:9}, 96.000000043",
            "{NR}, 43",
            "Büro_{NR:3}, Büro_043"
    })
    void fuelltPlatzhalterUndLaesstFesteZeichenStehen(String muster, String erwartet) {
        assertThat(NummernMuster.von(muster).fuelle(new NummernWerte(TAG, "1042", 96, 43))).isEqualTo(erwartet);
    }

    /** Die Stellenzahl ist eine Mindestlänge: Zahlen darüber werden länger, nie abgeschnitten. */
    @Test
    void laengereZahlenWerdenNieAbgeschnitten() {
        assertThat(NummernMuster.von("{KJ:3}{NR:2}").fuelle(new NummernWerte(TAG, null, 1000, 100))).isEqualTo("1000100");
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "   ", "{JJJJ}", "{NR}{NR}", "{NR}-{NR:3}", "{KJ}{KJ:2}{NR}", "{nr}", "{NR:0}", "{NR:10}",
            "{NR:}", "{NR:x}", "{KJ:0}{NR}", "{TT}{NR}", "{NR", "NR}", "{{NR}}", "{NR} x", "A B{NR}", "{NR};", "{NR}\"",
            "<b>{NR}", "'; DROP TABLE projekt; --{NR}", "{NR}\n", "{NR}\\", "{NR}:", "{NR}#", "{NR}\u00a0", "{NR}€",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZABCDEFGHIJK{NR}" })
    void lehntUngueltigeMusterMitKlartextAb(String muster) {
        assertThatThrownBy(() -> NummernMuster.von(muster)).isInstanceOf(UngueltigeEingabeException.class)
                .satisfies(e -> assertThat(e.getMessage()).isNotBlank().doesNotContain("Sie ", "DROP", "<b>"));
    }

    @Test
    void fehlendesMusterIstKeinServerfehler() {
        assertThatThrownBy(() -> NummernMuster.von(null)).isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    void sehrLangeEingabeWirdSofortAbgelehnt() {
        String boese = "{".repeat(500_000) + "NR";
        Assertions.assertTimeoutPreemptively(Duration.ofSeconds(1), () ->
                assertThatThrownBy(() -> NummernMuster.von(boese)).isInstanceOf(UngueltigeEingabeException.class));
    }

    @Test
    void kenntSeinePlatzhalter() {
        NummernMuster muster = NummernMuster.von("{JJ}-{KJ:3}{NR:2}");
        assertThat(muster.hatJahr()).isTrue();
        assertThat(muster.hatMonat()).isFalse();
        assertThat(muster.hatKundennummer()).isFalse();
        assertThat(muster.hatKundeImJahr()).isTrue();
        assertThat(muster.brauchtKunde()).isTrue();
    }
}
