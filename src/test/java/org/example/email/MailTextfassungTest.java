package org.example.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Lesbare Textfassung einer HTML-Mail: gleicher Inhalt, ohne Technik. */
class MailTextfassungTest {

    @Test
    @DisplayName("Absätze mit Leerzeile, <br> und <div> mit neuer Zeile, Leerraum im Quelltext zählt nicht")
    void absaetzeUndZeilen() {
        assertThat(MailTextfassung.aus("""
                <p>Hallo   <b>Max</b>
                   Mustermann,</p>
                <p>erste Zeile<br/>zweite Zeile<br></p><div>dritte</div><div>vierte</div><div><br></div><div>fünfte</div>
                """)).isEqualTo("Hallo Max Mustermann,\n\nerste Zeile\nzweite Zeile\n\ndritte\nvierte\n\nfünfte");
    }

    @Test
    @DisplayName("Kopf, Titel, Stile, Skripte, Kommentare und versteckte Vorschauzeilen fehlen")
    void ohneUnsichtbares() {
        String text = MailTextfassung.aus("""
                <html><head><title>Titel</title><style>p{color:red}</style></head><body>
                <div style="font-size:0; DISPLAY : none !important">Vorschauzeile <a href="https://example.com/v">mehr</a></div>
                <span hidden>versteckt</span><span style="visibility:hidden">unsichtbar</span>
                <!-- Kommentar --><!--[if mso]><p>Nur Outlook</p><![endif]-->
                <style>.a{}</style><script>alert(1)</script><template>Muster</template>
                <p>Sichtbar</p></body></html>
                """);
        assertThat(text).isEqualTo("Sichtbar");
    }

    @Test
    @DisplayName("Tabellen: je Zeile eine Zeile, Zellen getrennt, leere Zellen und Zell-Absätze stören nicht")
    void tabellen() {
        assertThat(MailTextfassung.aus("""
                <p>Übersicht</p><table><tr><th>Position</th><th>Preis</th></tr>
                <tr><td><p>Geländer</p></td><td>&nbsp;</td><td><p>1.200,00&nbsp;€</p></td></tr>
                <tr><td></td><td>Telefon:</td><td>0123</td></tr></table>Ende"""))
                .isEqualTo("Übersicht\n\nPosition | Preis\nGeländer | 1.200,00 €\nTelefon: 0123\n\nEnde");
    }

    @Test
    @DisplayName("Listen mit Strich bzw. Nummer, auch verschachtelt und mit Absatz im Punkt")
    void listen() {
        assertThat(MailTextfassung.aus(
                "<ul><li>Tor</li><li><p>Zaun</p></li><li></li></ul><ol><li>messen<ul><li>Breite</li></ul></li><li>bauen</li></ol>Ende"))
                .isEqualTo("- Tor\n- Zaun\n\n1. messen\n- Breite\n2. bauen\n\nEnde");
    }

    @ParameterizedTest
    @DisplayName("Links: „Linktext: Adresse“, nur die Adresse bei gleichem Text, sonst nur Text")
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "<a href=\"https://example.com/a?x=1&amp;y=2\">Jetzt <b>ansehen</b></a> | Jetzt ansehen: https://example.com/a?x=1&y=2",
            "<a href=\"https://example.com/a\">Hier klicken:</a> | Hier klicken: https://example.com/a",
            "<a href=\"https://example.com/a\"> https://example.com/a </a> | https://example.com/a",
            "Web <a href=\"https://www.example.com/\">www.example.com</a> gern | Web https://www.example.com/ gern",
            "<a href=\"HTTPS://example.com/\"><img src=\"cid:logo\"></a> | HTTPS://example.com/",
            "<a href=\"https://example.com/a b\">X</a> | X: https://example.com/a%20b",
            "<a href=\"mailto:max@example.com\">max@example.com</a> | max@example.com",
            "<a href=\"mailto:max@example.com\">Schreib uns</a> | Schreib uns: max@example.com",
            "<a href=\"MAILTO:max@example.com?subject=Hallo&amp;body=x\">Schreib uns</a> | Schreib uns: max@example.com",
            "<a href=\"mailto:max@example.com?subject=Hallo\">Max@Example.com</a> | Max@Example.com",
            "<a href=\"mailto:max@example.com\"><img src=\"cid:brief\"></a> | max@example.com",
            "<a href=\"mailto:max%2Btest@example.com\">Schreib uns</a> | Schreib uns: max+test@example.com",
            "<a href=\"mailto:?subject=Tipp\">Weitersagen</a> | Weitersagen",
            "<a href=\"tel:+49931123456\">Ruf an</a> | Ruf an: +49931123456",
            "<a href=\"tel:+49931123456\">+49 (0) 931 / 12 34-56</a> | +49 (0) 931 / 12 34-56",
            "<a href=\"tel:0931123456\">Tel. 0931 123456</a> | Tel. 0931 123456",
            "<a href=\"tel:+49123\">0123</a> | 0123",
            "<a href=\"tel:004993112&#32;34\">0931 1234</a> | 0931 1234",
            "<a href=\"javascript:alert(1)\">Klick</a> | Klick",
            "<a href=\"data:text/html;base64,AAAA\">Datei</a> | Datei",
            "<a href=\"#oben\">nach oben</a> | nach oben",
            "<a>ohne Ziel</a> | ohne Ziel" })
    void links(String html, String text) {
        assertThat(MailTextfassung.aus(html)).isEqualTo(text);
    }

    @ParameterizedTest
    @DisplayName("Direkt anschließender Text klebt nicht an der Adresse, Satzzeichen bleiben dran")
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "<a href='https://a.de'>x</a><a href='https://b.de'>y</a> | x: https://a.de y: https://b.de",
            "<a href='https://a.de'><img></a><a href='https://b.de'><img></a> | https://a.de https://b.de",
            "<a href='https://a.de/x'>Hier</a><span>klicken</span> | Hier: https://a.de/x klicken",
            "<a href='https://a.de'>x</a> und | x: https://a.de und",
            "<a href='mailto:max@example.com'>Mail</a>oder | Mail: max@example.com oder",
            "(<a href='https://a.de'>x</a>), gut | (x: https://a.de), gut",
            "<a href='https://a.de'>x</a>.<a href='https://b.de'>y</a>! | x: https://a.de. y: https://b.de!",
            "<a href='https://a.de'>x</a>; ja: <a href='https://a.de'>x</a>? | x: https://a.de; ja: x: https://a.de?",
            "<a href='https://a.de'>x</a><br>neu | `x: https://a.de\nneu`" })
    void textNachLink(String html, String text) {
        assertThat(MailTextfassung.aus(html)).isEqualTo(text);
    }

    @ParameterizedTest
    @DisplayName("Block neben nacktem Text in der Zelle beginnt eine neue Zeile, geschützte Leerzeichen zählen nicht als Text")
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "Musterbau<div>Musterstr. 1</div> | Musterbau/Musterstr. 1",
            "Musterbau<p>Musterstr. 1</p>Musterstadt | Musterbau//Musterstr. 1//Musterstadt",
            "&nbsp;<p>Musterbau</p> &nbsp; | Musterbau" })
    void blockNebenTextInDerZelle(String zelle, String text) {
        assertThat(MailTextfassung.aus("<table><tr><td>" + zelle + "</td></tr></table>")).isEqualTo(text.replace("/", "\n"));
    }

    @ParameterizedTest
    @DisplayName("Nummerierte Liste beginnt bei start, ungültige Werte bei 1")
    @CsvSource({ "3,3", "abc,1", "'',1", "-2,1", "99999999999,1" })
    void listenbeginn(String start, int erste) {
        assertThat(MailTextfassung.aus("<ol start=\"" + start + "\"><li>a</li><li>b</li></ol>"))
                .isEqualTo(erste + ". a\n" + (erste + 1) + ". b");
    }

    @Test
    @DisplayName("Button-Link in Tabellenzelle und Link über einen ganzen Block")
    void linkBausteine() {
        assertThat(MailTextfassung.aus("<table><tr><td>A</td><td><a href=\"https://example.com/b\">B</a></td></tr></table>"
                + "<a href=\"https://example.com/c\"><div>C</div></a><p>D</p>"))
                .isEqualTo("A | B: https://example.com/b\n\nC: https://example.com/c\n\nD");
    }

    @Test
    @DisplayName("Entitäten werden genau einmal aufgelöst, unsichtbare Füllzeichen fallen weg")
    void entitaeten() {
        assertThat(MailTextfassung.aus("<p>Gel&auml;nder &amp; Tor &lt;90&gt; &#8364; &amp;lt;b&amp;gt;&#8203;&shy;&zwnj;</p>"))
                .isEqualTo("Geländer & Tor <90> € &lt;b&gt;");
    }

    @Test
    @DisplayName("<pre> behält Zeilen und Einrückung")
    void vorformatiert() {
        assertThat(MailTextfassung.aus("<p>Zitat</p><pre>Zeile 1\n  Zeile 2\r\n\nZeile 3</pre>Ende"))
                .isEqualTo("Zitat\n\nZeile 1\n  Zeile 2\n\nZeile 3\n\nEnde");
    }

    @Test
    @DisplayName("Eingebettete Bilder hinterlassen weder data: noch cid:, die Bildbeschreibung bleibt")
    void bilder() {
        assertThat(MailTextfassung.aus("<p>Gruß</p><img src=\"data:image/png;base64,AAAA\"><img src=\"cid:Firmenlogo\" alt=\"Musterbau\">"))
                .isEqualTo("Gruß\n\nMusterbau");
    }

    @Test
    @DisplayName("Nur Bilder ohne Beschreibung: Hinweis statt leerer Textfassung")
    void nurBilder() {
        assertThat(MailTextfassung.aus("<div><img src=\"cid:karte\"></div>")).isEqualTo(MailTextfassung.NUR_BILDER);
    }

    @ParameterizedTest
    @DisplayName("Leeres HTML ergibt leeren Text")
    @NullSource
    @ValueSource(strings = { "", "  \n", "<p>&nbsp;</p>", "<div style=\"display:none\"><img src=\"cid:x\"></div>" })
    void leer(String html) {
        assertThat(MailTextfassung.aus(html)).isEmpty();
    }

    @Test
    @DisplayName("Kaputtes, tief verschachteltes und sehr großes HTML bleibt schnell")
    void robust() {
        String tief = "<div>".repeat(20_000) + "Text";
        String gross = "<img src=\"data:image/png;base64," + "A".repeat(5_000_000) + "\">" + "<<<< ".repeat(50_000) + "<li>x".repeat(20_000);
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            assertThat(MailTextfassung.aus(tief)).isEqualTo("Text");
            assertThat(MailTextfassung.aus(gross)).contains("- x").doesNotContain("base64");
        });
    }

    @Test
    void zeileNachLinkInVorformatiertemTextBleibtUneingerueckt() {
        assertThat(MailTextfassung.aus("<pre><a href='https://a.de'>x</a>\nweiter</pre>"))
                .isEqualTo("x: https://a.de\nweiter");
    }
}
