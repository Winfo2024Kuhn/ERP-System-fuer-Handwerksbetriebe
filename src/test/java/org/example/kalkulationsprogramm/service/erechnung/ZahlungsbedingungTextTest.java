package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.math.BigDecimal;
import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ZahlungsbedingungTextTest {

    @ParameterizedTest(name = "„{0}“ → Skonto {1} Tage / {2} %, netto {3}")
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            "  8 Tage/  2% Skonto/ 30 Tage netto | 8 | 2 | 30",
            "Zahlung innerh. 14 Tage mit 2 % Skonto Zahlung innerh. 30 Tage rein netto | 14 | 2 | 30",
            "14 Tage 3% Skonto, 30 Tage netto | 14 | 3 | 30",
            "bei Zahlung binnen 10 Tagen 2% Skonto | 10 | 2 | -",
            "2% Skonto bei Zahlung innerhalb von 10 Tagen, 30 Tage netto | 10 | 2 | 30",
            "Skonto: 3 % bei Zahlung innerhalb 7 Tagen | 7 | 3 | -",
            "10 Tage 2,5 % Skonto, 45 Tage netto | 10 | 2.5 | 45",
            "10 Tage 2 %, 30 Tage netto | 10 | 2 | 30",
            "30 Tage netto, 10 Tage 2 % Skonto | 10 | 2 | 30",
            "netto innerhalb 30 Tagen, 2 % Skonto 8 Tage | 8 | 2 | 30",
    })
    @DisplayName("Skonto und Netto-Tage aus üblichen Schreibweisen")
    void skontoUndNetto(String text, Integer skontoTage, BigDecimal prozent, Integer nettoTage) {
        ZahlungsbedingungText gelesen = ZahlungsbedingungText.lies(text);

        assertThat(gelesen.skonto()).containsExactly(new ERechnungSkonto(skontoTage, prozent));
        assertThat(gelesen.nettoTage()).isEqualTo(nettoTage);
    }

    @ParameterizedTest(name = "„{0}“ → netto {1}")
    @CsvSource(delimiter = '|', value = {
            "10 Tage netto | 10",
            "zahlbar innerhalb 30 Tagen | 30",
            "Zahlbar innerhalb von 14 Tagen ohne Abzug. | 14",
            "Zahlungsziel: 21 Tage | 21",
            "sofort netto Kasse | 0",
            "rein netto | 0",
            "Zahlbar sofort ohne Abzug | 0",
            "2 % Skonto, zahlbar netto innerhalb 30 Tagen | 30",
            "2% Skonto, netto 30 Tage | 30",
            "3% Skonto bei sofortiger Zahlung, sonst 30 Tage | 30",
            "30 Tage netto ohne 2% Skonto | 30",
            "Rechnung vom 16.12.2026, zahlbar innerhalb 14 Tagen | 14",
    })
    @DisplayName("Nur Netto-Tage, kein Skonto")
    void nurNetto(String text, int nettoTage) {
        ZahlungsbedingungText gelesen = ZahlungsbedingungText.lies(text);

        assertThat(gelesen.skonto()).isEmpty();
        assertThat(gelesen.nettoTage()).isEqualTo(nettoTage);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "8 Tage",
            "Lieferung innerhalb 8 Tagen",
            "19 % MwSt, Lieferung in 5 Tagen",
            "Zahlbar bis 16.12.2026 ohne Abzug.",
            "#SKONTO#TAGE=14#PROZENT=2.00#BASISBETRAG=266.79#",
            "0 Tage 0 % Skonto",
            "<script>alert(1)</script>",
            "'; DROP TABLE lieferant_dokument; --",
            "bei sofortiger Zahlung 3 % Skonto",
            "Vorgang 2026 Tage netto",
    })
    @DisplayName("Ohne Bezug zu Zahlung, Skonto oder netto: nichts erkannt")
    void nichtsErkannt(String text) {
        ZahlungsbedingungText gelesen = ZahlungsbedingungText.lies(text);

        assertThat(gelesen.skonto()).isEmpty();
        assertThat(gelesen.nettoTage()).isNull();
    }

    @Test
    @DisplayName("XRechnung-Zeilen (#SKONTO#…) zählen nicht als Freitext, der Rest der Beschreibung schon")
    void xrechnungZeileUeberspringen() {
        ZahlungsbedingungText gelesen = ZahlungsbedingungText.lies(
                "#SKONTO#TAGE=14#PROZENT=2.00#BASISBETRAG=266.79#\n"
                        + "Zahlung innerh. 14 Tage mit 2 % Skonto Zahlung innerh. 30 Tage rein netto");

        assertThat(gelesen.skonto()).containsExactly(new ERechnungSkonto(14, new BigDecimal("2")));
        assertThat(gelesen.nettoTage()).isEqualTo(30);
    }

    @Test
    @DisplayName("Mehrere Skonto-Stufen: alle, die kürzeste Frist zuerst")
    void mehrereStufen() {
        ZahlungsbedingungText gelesen = ZahlungsbedingungText.lies(
                "14 Tage 2 % Skonto, 7 Tage 3 % Skonto, 30 Tage netto");

        assertThat(gelesen.skonto()).containsExactly(
                new ERechnungSkonto(7, new BigDecimal("3")), new ERechnungSkonto(14, new BigDecimal("2")));
        assertThat(gelesen.nettoTage()).isEqualTo(30);
    }

    @Test
    @DisplayName("Sehr lange Eingabe: wird gekürzt, läuft schnell und wirft nicht")
    void langeEingabe() {
        String lang = "1 Tag ".repeat(50_000) + "% Skonto " + "netto ".repeat(50_000);

        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> ZahlungsbedingungText.lies(lang));
    }
}
