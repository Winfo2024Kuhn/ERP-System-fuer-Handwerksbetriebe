package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

class KiVorschauLeserTest {

    /** Nicht Erkanntes bleibt leer; „false“ hieße, das Papier sagt ausdrücklich „offen“. */
    @ParameterizedTest
    @CsvSource(value = { "true;true", "false;false", "'\"true\"';true", "'\"vielleicht\"';null", "'\"\"';null", "null;null" },
            delimiter = ';', nullValues = "-")
    void bereitsGezahltNurWennErkannt(String gelesen, String erwartet) {
        var vorschau = new KiVorschauLeser(JsonMapper.builder().build())
                .parseJsonToAnalyzeResponse("{\"dokumentTyp\":\"RECHNUNG\",\"bereitsGezahlt\":" + gelesen + "}");

        assertThat(String.valueOf(vorschau.getBereitsGezahlt())).isEqualTo(erwartet);
    }
}
