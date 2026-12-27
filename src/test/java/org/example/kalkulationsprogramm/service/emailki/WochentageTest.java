package org.example.kalkulationsprogramm.service.emailki;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class WochentageTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Tor ist Do fertig|Do|true", "Wir liefern Sa nochmal an|Sa|true", "Wir kommen Mo um 8 Uhr|Mo|true", "bis Fr. fertig|Fr|true",
            "Das ist ein Do it yourself Bausatz|Do|false", "Rufen Sie Di Mustermann an|Di|false", "sonst Fr. Mustermann anrufen|Fr|false",
            "DAS PASST SO FÜR UNS|SO|false", "Strahlen auf Sa 2,5 bitte|Sa|false", "Hallo Herr Do|Do|false"})
    @DisplayName("Sicher ein Wochentag oder nur vielleicht")
    void eindeutig(String text, String kurz, boolean erwartet) {
        int start = text.indexOf(kurz);
        assertThat(Wochentage.istEindeutig(text, start, start + kurz.length())).isEqualTo(erwartet);
    }
}
