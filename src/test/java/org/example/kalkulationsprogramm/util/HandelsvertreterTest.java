package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class HandelsvertreterTest {

    @ParameterizedTest
    @ValueSource(strings = { "Vertreter", "Handelsvertreter", "Vertretung", "VERTRETER Süd", " handelsvertretung " })
    @DisplayName("Aufgaben mit „vertret“ (wie die aus V450 übernommenen „Vertreter“) sind Handelsvertreter")
    void vertreter(String aufgabe) {
        assertThat(Handelsvertreter.istVertreter(aufgabe)).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "Innendienst", "Außendienst", "Buchhaltung", "Vertrieb" })
    @DisplayName("Alle anderen Aufgaben sind keine Handelsvertreter")
    void keinVertreter(String aufgabe) {
        assertThat(Handelsvertreter.istVertreter(aufgabe)).isFalse();
    }
}
