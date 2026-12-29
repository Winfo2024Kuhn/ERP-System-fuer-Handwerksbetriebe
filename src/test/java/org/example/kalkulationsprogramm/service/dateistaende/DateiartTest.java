package org.example.kalkulationsprogramm.service.dateistaende;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DateiartTest {

    @ParameterizedTest
    @ValueSource(strings = { "a.xls", "a.xlsx", "a.XLSM", "a.sza", "Halle.v2.TCD" })
    void passendeDateiarten(String name) {
        assertThat(Dateiart.hatStaende(name)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "a.pdf", "a.jpg", "a.csv", "a.xlsb", "xlsx", "a.", "", "a.xlsx.exe" })
    void andereDateiarten(String name) {
        assertThat(Dateiart.hatStaende(name)).isFalse();
    }

    @Test
    void ohneNamenKeineStaende() {
        assertThat(Dateiart.hatStaende(null)).isFalse();
    }

    @Test
    void sperrdateiGibtEsNurBeiExcel() {
        assertThat(Dateiart.istExcel("a.XLSX")).isTrue();
        assertThat(Dateiart.istExcel("a.sza")).isFalse();
    }
}
