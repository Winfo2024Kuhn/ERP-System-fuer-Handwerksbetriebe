package org.example.kalkulationsprogramm.service.emailki;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class MailzeilenTest {

    @ParameterizedTest
    @ValueSource(strings = {"Hier ist der überarbeitete Text:", "Hier ist die E-Mail:", "Verbesserte Version:",
            "Überarbeitete Version:", "Optimierte E-Mail:", "Antwort:", "Gerne, hier ist der Text:",
            "Natürlich! Hier die Version:", "Selbstverständlich: "})
    @DisplayName("Typische Ankündigungen der KI sind Einleitungen")
    void einleitung(String zeile) {
        assertThat(Mailzeilen.istEinleitung(zeile)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Klar, wir kommen um 8:30 Uhr.", "Gerne können wir den Termin verschieben.",
            "Sicher ist: 10 m reichen nicht.", "Guten Tag Herr Mustermann,", "Termine:", ""})
    @DisplayName("Sätze mit Inhalt sind keine Einleitung")
    void keineEinleitung(String zeile) {
        assertThat(Mailzeilen.istEinleitung(zeile)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Mit freundlichen Grüßen", "Viele Grüße", "Freundliche Grüße", "Beste Grüße", "Herzliche Grüße",
            "Liebe Grüße", "Gruss", "Gruß", "Gruesse", "VG", " LG ", "MfG", "Best regards", "Kind regards", "Viele Grüße, Max",
            "LG Max Mustermann", "Mit freundlichen Grüßen aus Musterstadt"})
    @DisplayName("Reine Grußformeln, auch mit Name in derselben Zeile")
    void gruss(String zeile) {
        assertThat(Mailzeilen.istGruss(zeile)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Viele Grüße an alle", "LG, bitte Schlüssel mitbringen", "Viele Grüße, wir kommen am 5.1.",
            "Wir kommen Montag.", ""})
    @DisplayName("Ein Gruß mit Inhalt ist keine reine Grußformel")
    void keinGruss(String zeile) {
        assertThat(Mailzeilen.istGruss(zeile)).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Max|true", "max|true", "Max Mustermann|true", "i.A. Erika von Muster|true",
            "Mustermann Metallbau GmbH|true", "PS: Schlüssel|false", "Bitte Rückruf|false", "Dienstag 8 Uhr|false",
            "Schlüssel mitbringen|false", "bitte|false", "Danke Max|false", "[Ihr Name]|true", "Dringend|false", "Zaun Baustelle Nord|false", "Schlosskasten|false", "Mustermann|true", "Silvia Testhuber|true",
            "Musterfirma GmbH|true", "[Termin eintragen]|false", "Das passt.|false"})
    @DisplayName("Name oder Firma nach dem Gruß, aber kein Inhalt")
    void name(String zeile, boolean erwartet) {
        assertThat(Mailzeilen.istName(zeile)).isEqualTo(erwartet);
    }

    @Test
    @DisplayName("Rahmen am Ende: nur Gruß und Name, nie was danach kommt")
    void schluss() {
        assertThat(Mailzeilen.schlusszeilen(List.of("Text", "", "Viele Grüße", "Max", "", "PS: Schlüssel"))).containsExactly(2, 3);
        assertThat(Mailzeilen.schlusszeilen(List.of("Text", "LG", "Max", ""))).containsExactly(1, 2, 3);
        assertThat(Mailzeilen.schlusszeilen(List.of("Viele Grüße an alle", "a b.", "c"))).isEmpty();
        assertThat(Mailzeilen.schlusszeilen(List.of())).isEmpty();
        assertThat(Mailzeilen.schlusszeilen(List.of("Text", "LG", "Dringend"))).containsExactly(1);
        assertThat(Mailzeilen.schlusszeilen(List.of("Text", "LG", "Max", "Zaun Baustelle Nord"))).containsExactly(1, 2);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Hallo Herr Mustermann,|''", "Guten Tag|''", "hallo max|''",
            "Hallo Max, kommst du morgen?|kommst du morgen?", "Sehr geehrte Damen und Herren,|''",
            "Lieber Montag als Dienstag|Lieber Montag als Dienstag", "hallo wir kommen am 5.|hallo wir kommen am 5.",
            "Lieber Max,|''", "Passt morgen?|Passt morgen?", "Hallo passt so|Hallo passt so", "hallo klappt|hallo klappt", "Hallo silvia|''",
            "Hallo Herr Mustermann danke für die Zeichnungen, wir kommen Dienstag.|Hallo Herr Mustermann danke für die Zeichnungen, wir kommen Dienstag.",
            "Hallo zusammen, passt|passt", "Hallo Herr Sonntag,|''", "Hallo Herr Freitag, passt|passt", "Guten Tag Frau Keller|''", "hallo frau sonntag,|''",
            "Hallo Herr Mustermann Dienstag passt|Hallo Herr Mustermann Dienstag passt", "Hallo Sonntag passt|Hallo Sonntag passt", "Guten Tag Frau Dr. Testhuber,|''", "Hallo Termin steht, bis dann|Hallo Termin steht, bis dann"})
    @DisplayName("Die Anrede zählt nicht zum Inhalt, der Rest der Zeile schon")
    void anrede(String zeile, String rest) {
        assertThat(Mailzeilen.ohneAnrede(zeile)).isEqualTo(rest);
    }

    @Test
    @DisplayName("Lange Zeilen laufen in linearer Zeit (ReDoS)")
    void keinReDoS() {
        String lang = "Viele Grüße " + "a ".repeat(100_000);
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            Mailzeilen.istGruss(lang);
            Mailzeilen.istName(lang);
            Mailzeilen.ohneAnrede("Hallo " + lang);
        });
    }
}
