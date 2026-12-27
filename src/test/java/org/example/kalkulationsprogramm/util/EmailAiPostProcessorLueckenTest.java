package org.example.kalkulationsprogramm.util;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EmailAiPostProcessorLueckenTest {

    @Test
    @DisplayName("null -> null, leer/Leerraum -> leer")
    void leer() {
        assertNull(EmailAiPostProcessor.sanitizePlainText(null));
        assertEquals("", EmailAiPostProcessor.sanitizePlainText(""));
        assertEquals("", EmailAiPostProcessor.sanitizePlainText("  \r\n  "));
    }

    @Test
    @DisplayName("CRLF/CR werden zu LF, mehr als zwei Leerzeilen werden auf eine reduziert")
    void zeilenumbrueche() {
        assertEquals("A\n\nB\nC",
                EmailAiPostProcessor.sanitizePlainText("A\r\n\r\n\r\n\r\nB\rC"));
    }

    @Test
    @DisplayName("Codeblock mit Sprachangabe wird entfernt, Inhalt bleibt")
    void codeFenceMitSprache() {
        assertEquals("Hallo Max", EmailAiPostProcessor.sanitizePlainText("```text\nHallo Max\n```"));
        assertEquals("Hallo Max", EmailAiPostProcessor.sanitizePlainText("```\nHallo Max\n```\n\n"));
    }

    @Test
    @DisplayName("Normale Zeile mit Doppelpunkt ohne Schluesselwort bleibt erhalten")
    void doppelpunktOhneSchluessel() {
        String text = "Termine:\n- Montag\n- Dienstag";
        assertEquals(text, EmailAiPostProcessor.sanitizePlainText(text));
    }

    @Test
    @DisplayName("Mehrere Markdown-Ueberschriften und Leerzeilen am Anfang werden entfernt, Aufzaehlungen bleiben")
    void ueberschriften() {
        assertEquals("- Punkt 1\n- Punkt 2",
                EmailAiPostProcessor.sanitizePlainText("# Titel\n\n## Untertitel\n- Punkt 1\n- Punkt 2"));
    }

    @Test
    @DisplayName("Umschliessende Anfuehrungszeichen werden entfernt, ungepaarte nicht")
    void anfuehrungszeichen() {
        assertEquals("Hallo", EmailAiPostProcessor.sanitizePlainText("\"Hallo\""));
        assertEquals("Hallo", EmailAiPostProcessor.sanitizePlainText("'Hallo'"));
        assertEquals("\"Hallo", EmailAiPostProcessor.sanitizePlainText("\"Hallo"));
        assertEquals("\"", EmailAiPostProcessor.unwrapSymmetricQuotes("\""));
    }

    @Test
    @DisplayName("Kombination aus Fence, Ueberschrift und Anfuehrungszeichen")
    void kombination() {
        String in = "```\n# Entwurf\n\n\"Guten Tag,\n\nwir kommen Montag.\"\n```";
        assertEquals("Guten Tag,\n\nwir kommen Montag.", EmailAiPostProcessor.sanitizePlainText(in));
    }

    @Test
    @DisplayName("HTML/Script im KI-Text wird nicht interpretiert, sondern unveraendert durchgereicht")
    void htmlBleibtText() {
        assertEquals("<script>alert(1)</script>",
                EmailAiPostProcessor.sanitizePlainText("<script>alert(1)</script>"));
    }

    @Test
    @DisplayName("Sehr langer Text mit vielen Zeilen laeuft ohne Backtracking-Probleme durch")
    void langerText() {
        String text = ("x".repeat(100) + "\n").repeat(20_000) + "\n\n\n\n";
        long start = System.nanoTime();
        String out = EmailAiPostProcessor.sanitizePlainText(text);
        assertTrue((System.nanoTime() - start) / 1_000_000 < 5_000);
        assertTrue(out.startsWith("xxxx"));
    }
}
