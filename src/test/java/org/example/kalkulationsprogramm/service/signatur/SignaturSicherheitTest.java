package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Dieselben Fälle wie früher in signaturSicherheit.test.ts. */
class SignaturSicherheitTest {

    private static final String PNG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";

    @ParameterizedTest
    @CsvSource({
            "https://www.example.com/seite, https://www.example.com/seite",
            "http://example.com, http://example.com/",
            "HTTPS://Example.COM/Seite, https://example.com/Seite",
            "www.mustermann-metallbau.example, https://www.mustermann-metallbau.example/",
            "https://example.com?a=1, https://example.com/?a=1",
            "https://müller.example/schön, https://xn--mller-kva.example/sch%C3%B6n",
            "https://example.com/a b, https://example.com/a%20b" })
    @DisplayName("Links: http und https, ohne Schema mit https ergänzt")
    void links(String eingabe, String erwartet) {
        assertThat(SignaturSicherheit.link(eingabe)).isEqualTo(erwartet);
    }

    @ParameterizedTest
    @ValueSource(strings = { "javascript:alert(1)", "JavaScript:alert(1)", " java\tscript:alert(1)", "data:text/html,<b>x</b>",
            "mailto:max@example.com", "/intern", "//boese.example.com", "\\\\server\\x", "", "https://", "https://a\"b.example",
            "https://max@boese.example/", "vbscript:x" })
    @DisplayName("Gefährliche und unvollständige Links ergeben leer")
    void boeseLinks(String eingabe) {
        assertThat(SignaturSicherheit.link(eingabe)).isEmpty();
    }

    @Test
    @DisplayName("Bilder: Link oder PNG/JPG/GIF/WebP bis 1 MB, nie SVG oder HTML")
    void bilder() {
        assertThat(SignaturSicherheit.bild(PNG)).isEqualTo(PNG);
        assertThat(SignaturSicherheit.bild("https://example.com/logo.png")).isEqualTo("https://example.com/logo.png");
        assertThat(SignaturSicherheit.bild("http://example.com/logo.png")).isEmpty();
        assertThat(SignaturSicherheit.bild("data:image/svg+xml;base64,PHN2Zz4=")).isEmpty();
        assertThat(SignaturSicherheit.bild("data:text/html;base64,PGI+")).isEmpty();
        assertThat(SignaturSicherheit.bild("data:image/png;base64,AA\"onerror=\"x")).isEmpty();
        assertThat(SignaturSicherheit.bild("data:image/png;base64,")).isEmpty();
        assertThat(SignaturSicherheit.bild("javascript:alert(1)")).isEmpty();
        assertThat(SignaturSicherheit.bild("www.example.com/logo.png")).isEmpty();
        assertThat(SignaturSicherheit.bild("/api/datei/1")).isEmpty();
        assertThat(SignaturSicherheit.bild("data:image/png;base64," + "A".repeat(1_398_120))).isEmpty();
    }

    @Test
    @DisplayName("Telefon, E-Mail, WhatsApp und Profile")
    void kontaktLinks() {
        assertThat(SignaturSicherheit.telefonLink("+49 (931) 123-456")).isEqualTo("tel:+49931123456");
        assertThat(SignaturSicherheit.telefonLink("keine Nummer")).isEmpty();
        assertThat(SignaturSicherheit.mailLink("max@example.com")).isEqualTo("mailto:max@example.com");
        for (String falsch : new String[] { "max@example", "max\"onmouseover=\"x@example.com", "a@b@example.com", "@example.com", "max@.example.com", "max@example.com." }) {
            assertThat(SignaturSicherheit.mailLink(falsch)).isEmpty();
        }
        assertThat(SignaturSicherheit.whatsappLink("0171 1234567")).isEqualTo("https://wa.me/491711234567");
        assertThat(SignaturSicherheit.whatsappLink("0049 171 1234567")).isEqualTo("https://wa.me/491711234567");
        assertThat(SignaturSicherheit.whatsappLink("wa.me/491711234567")).isEqualTo("https://wa.me/491711234567");
        assertThat(SignaturSicherheit.whatsappLink("evilwhatsapp.com/x")).isEmpty();
        assertThat(SignaturSicherheit.whatsappLink("example.com/wa.me/49")).isEmpty();
        assertThat(SignaturSicherheit.profilLink("https://www.instagram.com/", "@mustermann")).isEqualTo("https://www.instagram.com/mustermann");
        assertThat(SignaturSicherheit.profilLink("https://www.facebook.com/", "www.facebook.com/mustermann")).isEqualTo("https://www.facebook.com/mustermann");
        assertThat(SignaturSicherheit.profilLink("https://www.facebook.com/", "@")).isEmpty();
        assertThat(SignaturSicherheit.websiteAnzeige("https://www.example.com/")).isEqualTo("www.example.com");
    }

    @Test
    @DisplayName("Farben: nur Hex, sonst Standardfarbe")
    void farben() {
        assertThat(SignaturSicherheit.farbe("#ABCDEF")).isEqualTo("#abcdef");
        assertThat(SignaturSicherheit.farbe("#abc")).isEqualTo("#aabbcc");
        assertThat(SignaturSicherheit.farbe("red;background:url(x)")).isEqualTo("#500010");
        assertThat(SignaturSicherheit.farbe(null)).isEqualTo("#500010");
        assertThat(SignaturSicherheit.kontrastFarbe("#500010")).isEqualTo("#ffffff");
        assertThat(SignaturSicherheit.kontrastFarbe("#fde047")).isEqualTo("#1f2937");
    }
}
