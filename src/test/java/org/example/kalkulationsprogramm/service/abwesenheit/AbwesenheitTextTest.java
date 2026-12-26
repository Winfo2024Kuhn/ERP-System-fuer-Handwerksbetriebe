package org.example.kalkulationsprogramm.service.abwesenheit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;

import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AbwesenheitTextTest {

    private final OutOfOfficeSchedule notiz = AbwesenheitTestdaten.notiz(AbwesenheitTestdaten.VON, AbwesenheitTestdaten.BIS, true);

    @Test
    @DisplayName("Beide Vorschläge enden mit der Grußformel, denn die Signatur bringt keine mit")
    void vorschlaegeMitGruss() {
        assertThat(AbwesenheitText.VORSCHLAG_PERSOENLICH.nachricht()).endsWith("bei Ihnen.</p><p>Mit freundlichen Grüßen</p>");
        assertThat(AbwesenheitText.VORSCHLAG_BETRIEB.nachricht()).endsWith("bei Ihnen.</p><p>Mit freundlichen Grüßen</p>");
    }

    @Test
    @DisplayName("Platzhalter: Datum deutsch, Betreff des Absenders, Groß/klein egal")
    void platzhalter() {
        notiz.setSubjectTemplate("Weg vom {{START}} bis {{Ende}}: {{subject}}");

        assertThat(AbwesenheitText.betreff(notiz, "Ihre Anfrage")).isEqualTo("Weg vom 23.12.2026 bis 10.01.2027: Ihre Anfrage");
        assertThat(AbwesenheitText.nachricht(notiz, "Ihre Anfrage"))
                .isEqualTo("<p>Ich bin vom 23.12.2026 bis 10.01.2027 nicht da.</p>");
    }

    @Test
    @DisplayName("$ und \\ im Betreff sind Text; Platzhalter im fremden Betreff werden nicht noch einmal ersetzt")
    void fremderBetreffIstNurText() {
        assertThat(AbwesenheitText.betreff(notiz, "Angebot 500$ \\ $1 {{title}}"))
                .isEqualTo("Automatische Antwort: Angebot 500$ \\ $1 {{title}}");
    }

    @Test
    @DisplayName("Zeilenumbrüche im fremden Betreff können keine Kopfzeilen einschleusen")
    void betreffOhneSteuerzeichen() {
        assertThat(AbwesenheitText.betreff(notiz, "Hallo\r\nBcc: max@mustermann.example"))
                .isEqualTo("Automatische Antwort: Hallo  Bcc: max@mustermann.example");
    }

    @Test
    @DisplayName("Fremder Betreff wird in der Nachricht maskiert, auch wenn er wie HTML aussieht")
    void betreffInHtmlMaskiert() {
        notiz.setBodyTemplate("<p>Zu {{subject}}</p>");
        assertThat(AbwesenheitText.nachricht(notiz, "<script>alert(1)</script><b>x</b>"))
                .contains("&lt;script&gt;", "&lt;b&gt;").doesNotContain("<script", "<b>");

        notiz.setBodyTemplate("Zu {{subject}}\nGruß & Dank");
        assertThat(AbwesenheitText.nachricht(notiz, "<b>x</b>"))
                .isEqualTo("<p>Zu &lt;b&gt;x&lt;/b&gt;<br/>Gruß &amp; Dank</p>");
    }

    @Test
    @DisplayName("{{title}} in alten Notizen wird immer „Abwesenheit“; der gespeicherte Titel (Grund) geht nie raus")
    void titelNieNachAussen() {
        notiz.setTitle("Knie-OP");
        notiz.setSubjectTemplate("Automatische Antwort: {{TITLE}}");
        assertThat(AbwesenheitText.betreff(notiz, "x")).isEqualTo("Automatische Antwort: Abwesenheit");
        notiz.setBodyTemplate("<p>{{Title}} bis {{ende}}</p>");
        assertThat(AbwesenheitText.nachricht(notiz, "x")).isEqualTo("<p>Abwesenheit bis 10.01.2027</p>");
        notiz.setBodyTemplate("{{title}} bis {{ende}}");
        assertThat(AbwesenheitText.nachricht(notiz, "x")).isEqualTo("<p>Abwesenheit bis 10.01.2027</p>");

        notiz.setSubjectTemplate("{{subject}}");
        assertThat(AbwesenheitText.betreff(notiz, null)).isEqualTo("Automatische Antwort");
        notiz.setSubjectTemplate(null);
        assertThat(AbwesenheitText.betreff(notiz, "Frage")).isEqualTo("Automatische Antwort: Frage");
        notiz.setBodyTemplate(null);
        assertThat(AbwesenheitText.nachricht(notiz, "Frage")).contains("23.12.2026").doesNotContain("Knie");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "NULL, Automatische Antwort: {{subject}}",
            "'  ', Automatische Antwort: {{subject}}",
            "Automatische Antwort: {{title}}, Automatische Antwort: {{subject}}",
            "{{Title}} - {{subject}}, - {{subject}}",
            "' Ich bin weg ', Ich bin weg",
            "'Weg\nBcc: x', Weg Bcc: x" })
    @DisplayName("Betreff beim Speichern: leer = Standard, ohne {{title}}, ohne Steuerzeichen")
    void betreffZumSpeichern(String eingabe, String erwartet) {
        assertThat(AbwesenheitText.betreffZumSpeichern(eingabe)).isEqualTo(erwartet);
    }

    @Test
    @DisplayName("Nachricht beim Speichern: Skripte raus, {{title}} raus, reiner Text bleibt Text")
    void nachrichtZumSpeichern() {
        assertThat(AbwesenheitText.nachrichtZumSpeichern("<p onclick=\"x()\">Hallo {{title}}</p><script>alert(1)</script>"))
                .isEqualTo("<p>Hallo </p>");
        assertThat(AbwesenheitText.nachrichtZumSpeichern("1 < 2; '; DROP TABLE x; --")).isEqualTo("1 < 2; '; DROP TABLE x; --");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "  ", "<p></p>", "<p>&nbsp;<br></p>", "<p>\u00a0</p>", "{{title}}" })
    void leereNachricht(String text) {
        assertThat(AbwesenheitText.istLeer(text)).isTrue();
    }

    @Test
    void nichtLeer() {
        assertThat(AbwesenheitText.istLeer("<p>Hallo</p>")).isFalse();
        assertThat(AbwesenheitText.istLeer("Hallo")).isFalse();
    }

    @Test
    @DisplayName("HTML-Erkennung ist linear, auch bei 100.000 spitzen Klammern (ReDoS)")
    void htmlErkennung() {
        String boese = "<a".repeat(50_000);
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
            assertThat(AbwesenheitText.istHtml(boese)).isFalse();
            assertThat(AbwesenheitText.istHtml(boese + ">")).isTrue();
        });
        assertThat(AbwesenheitText.istHtml(null)).isFalse();
        assertThat(AbwesenheitText.istHtml("1 < 2 und 3 > 2")).isFalse();
    }
}
