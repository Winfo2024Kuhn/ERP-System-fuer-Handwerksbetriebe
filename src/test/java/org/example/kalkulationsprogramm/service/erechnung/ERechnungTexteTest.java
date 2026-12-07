package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ERechnungTexteTest {

    @Test
    @DisplayName("Beträge, Preise, Mengen und Prozente in deutscher Schreibweise")
    void zahlen() {
        assertThat(ERechnungTexte.betrag(new BigDecimal("1234.5"))).isEqualTo("1.234,50");
        assertThat(ERechnungTexte.betrag(null)).isEmpty();
        assertThat(ERechnungTexte.preis(new BigDecimal("0.1234"))).isEqualTo("0,1234");
        assertThat(ERechnungTexte.preis(new BigDecimal("24.50"))).isEqualTo("24,50");
        assertThat(ERechnungTexte.menge(new BigDecimal("10.000"))).isEqualTo("10");
        assertThat(ERechnungTexte.menge(new BigDecimal("2.5"))).isEqualTo("2,5");
        assertThat(ERechnungTexte.prozent(new BigDecimal("19.00"))).isEqualTo("19 %");
        assertThat(ERechnungTexte.glatt(new BigDecimal("19.00"))).isEqualByComparingTo("19");
        assertThat(ERechnungTexte.glatt(new BigDecimal("7.5"))).isEqualTo(new BigDecimal("7.5"));
    }

    @Test
    @DisplayName("Datum: CII (20261202), UBL (2026-12-02, auch mit Zeitzone), Unsinn wird null")
    void datum() {
        LocalDate tag = LocalDate.of(2026, 12, 2);
        assertThat(ERechnungTexte.liesDatum("20261202")).isEqualTo(tag);
        assertThat(ERechnungTexte.liesDatum("2026-12-02")).isEqualTo(tag);
        assertThat(ERechnungTexte.liesDatum("2026-12-02+01:00")).isEqualTo(tag);
        assertThat(ERechnungTexte.liesDatum("02.12.2026")).isNull();
        assertThat(ERechnungTexte.liesDatum("20261340")).isNull();
        assertThat(ERechnungTexte.liesDatum(null)).isNull();
        assertThat(ERechnungTexte.datum(tag)).isEqualTo("02.12.2026");
        assertThat(ERechnungTexte.zeitraum(tag, tag.plusDays(3))).isEqualTo("02.12.2026 – 05.12.2026");
        assertThat(ERechnungTexte.zeitraum(tag, tag)).isEqualTo("02.12.2026");
        assertThat(ERechnungTexte.zeitraum(null, null)).isNull();
    }

    @Test
    @DisplayName("Einheiten, Rechnungsart, Zahlungsart und Steuerart als Wörter")
    void woerter() {
        assertThat(ERechnungTexte.einheit("H87")).isEqualTo("Stk");
        assertThat(ERechnungTexte.einheit("hur")).isEqualTo("Std");
        assertThat(ERechnungTexte.einheit("ZZ9")).isEqualTo("ZZ9");
        assertThat(ERechnungTexte.einheit(null)).isEmpty();
        assertThat(ERechnungTexte.rechnungsart("380", false)).isEqualTo("Rechnung");
        assertThat(ERechnungTexte.rechnungsart("381", false)).isEqualTo("Gutschrift");
        assertThat(ERechnungTexte.rechnungsart(null, true)).isEqualTo("Gutschrift");
        assertThat(ERechnungTexte.rechnungsart("999", false)).isEqualTo("Rechnung");
        assertThat(ERechnungTexte.zahlungsart("58", null)).isEqualTo("SEPA-Überweisung");
        assertThat(ERechnungTexte.zahlungsart("58", "Überweisung  bitte")).isEqualTo("Überweisung bitte");
        assertThat(ERechnungTexte.zahlungsart("1", null)).isNull();
        assertThat(ERechnungTexte.steuerart("S", new BigDecimal("19"))).isEqualTo("19 % USt");
        assertThat(ERechnungTexte.steuerart("AE", BigDecimal.ZERO)).contains("§ 13b");
        assertThat(ERechnungTexte.steuerart("E", BigDecimal.ZERO)).isEqualTo("steuerfrei");
    }

    @Test
    @DisplayName("Bemerkung: Themen-Kürzel fällt weg, Zeilen bleiben, Leerraum wird geglättet")
    void bemerkung() {
        assertThat(ERechnungTexte.bemerkung("#ZZZ#Fahrzeug:   Transporter")).isEqualTo("Fahrzeug: Transporter");
        assertThat(ERechnungTexte.bemerkung("  Zeile 1 \r\n\r\n   Zeile 2  ")).isEqualTo("Zeile 1\nZeile 2");
        assertThat(ERechnungTexte.bemerkung("Preis #1# bleibt")).isEqualTo("Preis #1# bleibt");
        assertThat(ERechnungTexte.bemerkung("#ZZZ#")).isNull();
        assertThat(ERechnungTexte.bemerkung(null)).isNull();
    }

    @Test
    @DisplayName("Zahlungsbedingungen: #SKONTO#- und #VERZUG#-Zeilen werden Sätze, Freitext bleibt")
    void zahlungsbedingungen() {
        assertThat(ERechnungTexte.zahlungsbedingungen(
                "#SKONTO#TAGE=7#PROZENT=2.00#\nZahlbar bis 16.12.2026 ohne Abzug.", "EUR"))
                .containsExactly("2 % Skonto bei Zahlung innerhalb von 7 Tagen", "Zahlbar bis 16.12.2026 ohne Abzug.");
        assertThat(ERechnungTexte.zahlungsbedingungen("#SKONTO#TAGE=14#PROZENT=3.00#BASISBETRAG=100.00#", "EUR"))
                .containsExactly("3 % Skonto bei Zahlung innerhalb von 14 Tagen (auf 100,00 EUR)");
        assertThat(ERechnungTexte.zahlungsbedingungen("#VERZUG#TAGE=30#PROZENT=9.5#", null))
                .containsExactly("9,5 % Verzugszinsen nach 30 Tagen");
        assertThat(ERechnungTexte.zahlungsbedingungen("#SKONTO#kaputt", "EUR")).containsExactly("#SKONTO#kaputt");
        assertThat(ERechnungTexte.zahlungsbedingungen(null, "EUR")).isEmpty();
    }

    @Test
    @DisplayName("Sehr lange Eingaben bremsen die Muster nicht aus (ReDoS)")
    void langeEingaben() {
        String lang = "#SKONTO#TAGE=" + "9".repeat(50_000);
        assertThat(ERechnungTexte.zahlungsbedingungen(lang, "EUR")).hasSize(1);
        assertThat(ERechnungTexte.bemerkung("#" + "A".repeat(50_000))).hasSize(50_001);
        assertThat(ERechnungTexte.einzeilig(" \t".repeat(50_000) + "x")).isEqualTo("x");
    }

    @Test
    @DisplayName("IBAN in Viererblöcken, andere Kontonummern unverändert")
    void iban() {
        assertThat(ERechnungTexte.iban("de02120300000000202051")).isEqualTo("DE02 1203 0000 0000 2020 51");
        assertThat(ERechnungTexte.iban("DE02 1203 0000 0000 2020 51")).isEqualTo("DE02 1203 0000 0000 2020 51");
        assertThat(ERechnungTexte.iban(" 123456 ")).isEqualTo("123456");
        assertThat(ERechnungTexte.iban(null)).isNull();
    }

    @Test
    @DisplayName("Skonto oder Verzug mit 0 Tagen oder 0 Prozent ist keine Bedingung – die Zeile entfällt")
    void leeresSkontoEntfaellt() {
        assertThat(ERechnungTexte.zahlungsbedingungen("#SKONTO#TAGE=0#PROZENT=0.00#\nZahlbar sofort ohne Abzug.", "EUR"))
                .containsExactly("Zahlbar sofort ohne Abzug.");
        assertThat(ERechnungTexte.zahlungsbedingungen("#SKONTO#TAGE=7#PROZENT=0.00#", "EUR")).isEmpty();
        assertThat(ERechnungTexte.zahlungsbedingungen("#SKONTO#TAGE=0#PROZENT=2.00#", "EUR")).isEmpty();
        assertThat(ERechnungTexte.zahlungsbedingungen("#VERZUG#TAGE=0#PROZENT=0#", "EUR")).isEmpty();
    }
}
