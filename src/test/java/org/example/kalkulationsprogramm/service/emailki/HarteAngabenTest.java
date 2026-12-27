package org.example.kalkulationsprogramm.service.emailki;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class HarteAngabenTest {

    private static java.util.List<String> fehlende(String vorher, String nachher) {
        return HarteAngaben.aus(nachher).fehlendeVon(HarteAngaben.aus(vorher));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "am 05.01.2027|am 5. Januar 2027", "am 5.1.|am 05.01.2027", "am 3.12.26, danke|am 03.12.2026", "um 8 Uhr|um 8:00 Uhr", "um 8.30 Uhr|um 8:30 Uhr", "von 8 bis 10 Uhr|8–10 Uhr",
            "halb 9|8:30 Uhr", "viertel vor 9|8:45 Uhr", "1200 €|1.200,00 Euro", "1.234,5 EUR|1.234,50 €", "zwei Tage|2 Tage", "3 Stück|drei Stück", "1 Woche|eine Woche",
            "dienstag|am Dienstag", "Tel. 0151 23456789|0151/234 567 89", "2,50 m|2,5 m", "12m breit|12 m breit",
            "siehe https://example.com/a.|https://example.com/a", "2027-01-05|5.1.2027",
            "Mo um 8 Uhr|Montag um 8 Uhr", "Montag 8 Uhr|Mo 8 Uhr", "Kommen Do.|am Donnerstag", "Sa oder So|Samstag oder Sonntag", "Mo-Fr|Montag bis Freitag",
            "am 15.1 um 9 Uhr|am 15.1. um 9 Uhr", "am 15.1 um 9 Uhr|am 15. Januar um 9 Uhr", "15 Januar|15.1.", "15. Jan.|15. Januar", "am 15.10|am 15. Oktober",
            "am 15. Januar|am 15.1", "15.1 m lang|15,1 m lang", "um 1430|um 14:30 Uhr", "um 730|um 7:30 Uhr", "ab 0800|ab 8 Uhr", "14:30 Uhr|um 1430",
            "um 8.30 da|um 8:30 Uhr da", "um 7 Uhr 30.|um 7:30 Uhr", "15.-17.1.|15.1. bis 17.1.", "dreiviertel 9|8:45 Uhr", "bis 1200 €|bis 1.200 €"})
    @DisplayName("Nur anders geschrieben ist nicht verloren")
    void gleichwertig(String vorher, String nachher) {
        assertThat(fehlende(vorher, nachher)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "am 5.1. kommen|am 6.1. kommen|5.1.", "um 8 Uhr|um 8:30 Uhr|8 Uhr", "um 8:30 Uhr|um 8 Uhr|8:30 Uhr", "1.200 €|1.300 €|1.200",
            "Dienstag passt|passt|Dienstag", "zwei Tage|einige Tage|zwei", "Mo um 8 Uhr|um 8 Uhr|Mo", "Kommen Do.|am Di.|Do", "Montage Mo oder Di|Montage|Di", "passt Sa?|passt|Sa",
            "am 15.10|am 15.1.|15.10", "um 1430|um 14 Uhr|1430", "am So kommen|kommen|So", "bis Fr. Nachmittag|bis Nachmittag|Fr", "15. Jan.|16. Januar|15. Jan", "Zaun, Mo Montage|Zaun, Montage|Mo", "Fr Aufmaß|Aufmaß|Fr", "am 5.1.2027|am 5. Januar|2027",
            "siehe https://example.com/a|siehe Link|https://example.com/a"})
    @DisplayName("Verlorene oder veränderte Angaben fallen auf")
    void verloren(String vorher, String nachher, String fehlt) {
        assertThat(fehlende(vorher, nachher)).anyMatch(f -> f.contains(fehlt));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"So passt das", "Das passt so.", "Do it yourself", "So oder so passt es", "So um den Dreh", "und so weiter",
            "So 3 Leute brauchen wir schon", "Fr. Mustermann kommt", "Herr und Fr. Mustermann", "Strahlen nach Sa 2 1/2", "DAS PASST SO.", "Herr Sonntag kommt",
            "max@mo.example", "Montage fertig", "Di Mustermann", "mach es so, dass es passt", "bis so weit"})
    @DisplayName("Was kein Wochentag sein muss, wird nicht verlangt")
    void keinWochentag(String text) {
        assertThat(fehlende(text, "")).noneMatch(f -> f.toLowerCase().matches("(?:mo|di|mi|do|fr|sa|so|sonntag|montag)\\.?"));
    }

    @Test
    @DisplayName("Artikel zählen nicht als Zahl")
    void artikel() {
        assertThat(fehlende("Ich habe eine Frage", "Dazu habe ich Fragen")).isEmpty();
    }

    @Test
    @DisplayName("Lange Eingaben laufen in linearer Zeit (ReDoS)")
    void keinReDoS() {
        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
            HarteAngaben.aus("1.".repeat(25_000));
            HarteAngaben.aus("0 ".repeat(25_000));
            HarteAngaben.aus("1".repeat(50_000));
        });
    }
}
