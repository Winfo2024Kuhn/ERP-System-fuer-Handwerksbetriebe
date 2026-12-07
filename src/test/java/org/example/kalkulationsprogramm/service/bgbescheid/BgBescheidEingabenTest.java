package org.example.kalkulationsprogramm.service.bgbescheid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Prüfung von Jahr, Beitrag und Lohnsumme eines Bescheids mit den Meldungen aus dem Vertrag. */
class BgBescheidEingabenTest {

    private static final String JAHR_MELDUNG = "Bitte ein Jahr zwischen 2000 und 2027 angeben.";
    private static final String BEITRAG_MELDUNG = "Bitte den Beitrag laut Bescheid eintragen (größer als 0 €).";
    private static final String LOHNSUMME_MELDUNG = "Bitte die Lohnsumme laut Bescheid eintragen (größer als 0 €).";

    @Test
    void jahrZwischen2000UndNaechstemJahr() {
        assertThat(BgBescheidEingaben.jahr("2025", 2026)).isEqualTo(2025);
        assertThat(BgBescheidEingaben.jahr(" 2000 ", 2026)).isEqualTo(2000);
        assertThat(BgBescheidEingaben.jahr("2027", 2026)).isEqualTo(2027);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "1999", "2028", "-1", "abc", "'; DROP TABLE bg_beitragsbescheid; --",
            "<script>alert(1)</script>", "99999999999999999999" })
    void ungueltigesJahr(String roh) {
        assertThatThrownBy(() -> BgBescheidEingaben.jahr(roh, 2026)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage(JAHR_MELDUNG);
    }

    @Test
    void beitragUndLohnsummeMitPunktAufCent() {
        assertThat(BgBescheidEingaben.beitrag("3786.00")).isEqualByComparingTo("3786.00");
        assertThat(BgBescheidEingaben.beitrag("3786").scale()).isEqualTo(2);
        assertThat(BgBescheidEingaben.beitrag("9999999.99")).isEqualByComparingTo("9999999.99");
        assertThat(BgBescheidEingaben.lohnsumme("176900.5")).isEqualByComparingTo("176900.50");
        assertThat(BgBescheidEingaben.lohnsumme("999999999.99")).isEqualByComparingTo("999999999.99");
        assertThat(BgBescheidEingaben.beitrag("0.005")).isEqualByComparingTo("0.01");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "0", "-5", "0.004", "10000000.00", "3.786,00", "abc", "1e5", "NaN",
            "'; DROP TABLE bg_beitragsbescheid; --", "<script>alert(1)</script>" })
    void ungueltigerBeitrag(String roh) {
        assertThatThrownBy(() -> BgBescheidEingaben.beitrag(roh)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage(BEITRAG_MELDUNG);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "0", "-1", "1000000000.00", "x" })
    void ungueltigeLohnsumme(String roh) {
        assertThatThrownBy(() -> BgBescheidEingaben.lohnsumme(roh)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage(LOHNSUMME_MELDUNG);
    }

    @Test
    void ueberlangeEingabeWirdAbgewiesen() {
        String lang = "1".repeat(10_001);
        assertThatThrownBy(() -> BgBescheidEingaben.beitrag(lang)).hasMessage(BEITRAG_MELDUNG);
        assertThatThrownBy(() -> BgBescheidEingaben.jahr(lang, 2026)).hasMessage(JAHR_MELDUNG);
    }
}
