package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class LeistungEinheitTest {

    @ParameterizedTest
    @CsvSource({ "km, km", "Std, Std", "psch, psch", "Sack, Sack", "m², m²" })
    void freieEinheitBleibtStehen(String eingabe, String erwartet) {
        assertThat(LeistungEinheit.bereinige(eingabe)).isEqualTo(erwartet);
    }

    @Test
    void trimmtUndFasstLeerraumZusammen() {
        assertThat(LeistungEinheit.bereinige("  lfd. \t\n  m  ")).isEqualTo("lfd. m");
        assertThat(LeistungEinheit.bereinige(" Sack ")).isEqualTo("Sack");
    }

    @Test
    void entferntSteuerzeichen() {
        assertThat(LeistungEinheit.bereinige("S\u0000td\u200B")).isEqualTo("Std");
        assertThat(LeistungEinheit.bereinige("a \u0007 b")).isEqualTo("a b");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   ", "\t\n", "\u0000\u0001" })
    void leereEingabeErgibtNull(String eingabe) {
        assertThat(LeistungEinheit.bereinige(eingabe)).isNull();
    }

    @ParameterizedTest
    @CsvSource({ "LAUFENDE_METER, m", "quadratmeter, m²", "Kilogramm, kg", "stueck, Stk", " STUECK , Stk" })
    void alteEnumNamenWerdenZurKurzform(String eingabe, String erwartet) {
        assertThat(LeistungEinheit.bereinige(eingabe)).isEqualTo(erwartet);
    }

    @Test
    void zuLangPruefen() {
        assertThat(LeistungEinheit.istZuLang("A".repeat(20))).isFalse();
        assertThat(LeistungEinheit.istZuLang("A".repeat(21))).isTrue();
        // Zeichen, nicht UTF-16-Einheiten: 20 Emojis passen in VARCHAR(20)
        assertThat(LeistungEinheit.istZuLang("🔧".repeat(20))).isFalse();
        assertThat(LeistungEinheit.istZuLang(null)).isFalse();
    }

    @Test
    void ersatzAusOrdnerOderStueck() {
        assertThat(LeistungEinheit.ersatzFuer(Verrechnungseinheit.QUADRATMETER)).isEqualTo("m²");
        assertThat(LeistungEinheit.ersatzFuer(null)).isEqualTo("Stk");
    }

    @Test
    void schadhafteZeichenBleibenReinerText() {
        assertThat(LeistungEinheit.bereinige("<script>")).isEqualTo("<script>");
        assertThat(LeistungEinheit.bereinige("'; DROP --")).isEqualTo("'; DROP --");
    }
}
