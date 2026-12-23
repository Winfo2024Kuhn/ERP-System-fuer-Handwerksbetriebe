package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CsvTextTest {

    @ParameterizedTest
    @ValueSource(strings = { "=1+1", "+49 1", "-10 Grad", "@Max Mustermann", "  =1+1", "\t=1", "\tTor", "\rTor" })
    void formelnWerdenText(String text) {
        assertThat(CsvText.ohneFormel(text)).isEqualTo("'" + text);
    }

    @Test
    void zelleFasstEinUndBleibtEinzeilig() {
        assertThat(CsvText.zelle("Tor; \"links\"\r\nund rechts")).isEqualTo("\"Tor; \"\"links\"\"  und rechts\"");
        assertThat(CsvText.zelle("RE-2026/12/00001")).isEqualTo("\"RE-2026/12/00001\"");
        assertThat(CsvText.zelle("")).isEqualTo("\"\"");
        assertThat(CsvText.zelle(null)).isEmpty();
    }
}
