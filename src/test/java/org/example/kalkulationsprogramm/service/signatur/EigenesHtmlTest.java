package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Eigenes HTML des Admins: Prüfung beim Hochladen und Einsetzen der Platzhalter. */
class EigenesHtmlTest {

    private static SignaturDaten max(String html) {
        return SignaturDaten.leer().toBuilder().vorlage("eigenes-html").eigenesHtml(html).name("Max Mustermann")
                .firma("Mustermann & Söhne").telefon("0931 123456").email("max@example.com")
                .website("www.example.com").zusatz("Zeile 1\nZeile 2").akzentfarbe("#123456").build();
    }

    private static String fertig(SignaturDaten daten) {
        return SignaturHtmlErzeuger.fertig(daten);
    }

    @Nested
    @DisplayName("Einsetzen")
    class Einsetzen {

        @Test
        @DisplayName("Texte, Links und Farbe landen an ihrer Stelle, Kleingedrucktes mit Zeilenumbruch")
        void werte() {
            String html = fertig(max("<p style=\"color:{{FARBE}}\">{{NAME}}, {{FIRMA}}</p><a href=\"{{TELEFON_LINK}}\">{{TELEFON}}</a>"
                    + "<a href=\"{{EMAIL_LINK}}\">{{EMAIL}}</a><a href=\"{{WEBSITE_LINK}}\">{{WEBSITE}}</a><p>{{ZUSATZ}}</p>"));
            assertThat(html).contains("color:#123456", "Max Mustermann, Mustermann &amp; Söhne", "href=\"tel:0931123456\"",
                    "href=\"mailto:max@example.com\"", "href=\"https://www.example.com/\"", "Zeile 1<br>Zeile 2");
        }

        @ParameterizedTest
        @ValueSource(strings = { "{{EMAIL}}", "{{ZUSATZ}}", "$1 \\0", "{{NAME}}" })
        @DisplayName("Ein Name, der wie ein Platzhalter aussieht, wird nicht noch einmal ersetzt")
        void keineZweiteErsetzung(String name) {
            String html = fertig(max("<p title=\"{{NAME}}\">{{NAME}}</p>").toBuilder().name(name).build());
            Document doc = Jsoup.parseBodyFragment(html);
            assertThat(doc.text()).isEqualTo(name);
            assertThat(doc.selectFirst("p").attr("title")).isEqualTo(name);
        }

        @Test
        @DisplayName("Skript im Namen und Ausbruch aus Attributen bleiben harmloser Text")
        void injektion() {
            String boese = "\"><script>alert(1)</script><img src=x onerror=alert(1)>";
            String html = fertig(max("<img src=\"{{LOGO}}\" alt=\"{{NAME}}\"><a href=\"{{WEBSITE_LINK}}\" title=\"{{FIRMA}}\">{{NAME}}</a>")
                    .toBuilder().name(boese).firma(boese).logoUrl("https://example.com/l.png").build());
            Document doc = Jsoup.parseBodyFragment(html);
            assertThat(doc.select("script")).isEmpty();
            assertThat(doc.select("img")).hasSize(1);
            assertThat(doc.select("[onerror]")).isEmpty();
            assertThat(doc.selectFirst("img").attr("alt")).isEqualTo(boese);
            assertThat(doc.selectFirst("a").text()).isEqualTo(boese);
        }

        @Test
        @DisplayName("javascript: in Website, E-Mail und Bildern ergibt keinen Link und kein Bild")
        void gefaehrlicheLinks() {
            String html = fertig(max("<a href=\"{{WEBSITE_LINK}}\">Web</a><a href=\"{{EMAIL_LINK}}\">Mail</a><a href=\"{{WEBSITE}}\">x</a>"
                    + "<img src=\"{{LOGO}}\"><img src=\"{{FOTO}}\"><img src=\"{{BANNER}}\">").toBuilder()
                    .website("javascript:alert(1)").email("javascript:alert(1)@example.com").logoUrl("javascript:alert(1)")
                    .fotoUrl("data:image/svg+xml;base64,PHN2Zz4=").bannerUrl("data:text/html;base64,PGI+").build());
            Document doc = Jsoup.parseBodyFragment(html);
            assertThat(html).doesNotContain("javascript", "svg", "text/html");
            assertThat(doc.select("a[href]")).isEmpty();
            assertThat(doc.select("img")).isEmpty();
        }

        @Test
        @DisplayName("Im style-Attribut wirkt nur {{FARBE}} – ein Name kann kein CSS einschleusen")
        void keinCssAusWerten() {
            String html = fertig(max("<p style=\"color:{{NAME}}\">{{FIRMA}}</p>").toBuilder()
                    .name("red;background:url(https://boese.example/x)").build());
            assertThat(html).doesNotContain("boese.example");
        }

        @Test
        @DisplayName("data-wenn: leere Angaben fallen weg, auch verschachtelt; das Attribut steht nie in der Signatur")
        void dataWenn() {
            String vorlage = "<table><tbody><tr data-wenn=\"FIRMA\"><td>{{FIRMA}} <span data-wenn=\"MOBIL\">Mobil {{MOBIL}}"
                    + "<b data-wenn=\"NAME\">{{NAME}}</b></span></td></tr><tr data-wenn=\"mobil\"><td>weg</td></tr>"
                    + "<tr data-wenn=\"FOTO\"><td>Foto</td></tr></tbody></table>";
            assertThat(Jsoup.parse(fertig(max(vorlage))).text()).isEqualTo("Mustermann & Söhne");
            String mitMobil = fertig(max(vorlage).toBuilder().mobil("0171 1").build());
            assertThat(Jsoup.parse(mitMobil).text()).isEqualTo("Mustermann & Söhne Mobil 0171 1Max Mustermann weg");
            assertThat(mitMobil).doesNotContain("data-wenn");
        }

        @Test
        @DisplayName("Unbekannte Platzhalter stehen nicht in der Mail, {{FOTO}} im Text zeigt keine Bilddaten")
        void unbekannt() {
            String html = fertig(max("<p>{{NAME}}{{GIBTSNICHT}}{{FOTO}}</p>").toBuilder().fotoUrl("https://example.com/f.png").build());
            assertThat(Jsoup.parse(html).text()).isEqualTo("Max Mustermann");
        }
    }

    @Nested
    @DisplayName("Prüfen beim Hochladen")
    class Pruefen {

        @Test
        @DisplayName("Skripte, Event-Handler, Stilblöcke raus – Platzhalter und data-wenn bleiben")
        void bereinigt() {
            var ergebnis = EigenesHtmlPruefung.pruefe("<html><head><title>Titel</title><style>p{color:red}</style></head><body>"
                    + "<p onclick=\"x()\" data-wenn=\"NAME\" style=\"color:{{FARBE}}\">{{NAME}}</p><script>alert(1)</script>"
                    + "<a href=\"{{EMAIL_LINK}}\">{{EMAIL}}</a><img src=\"{{LOGO}}\" alt=\"{{FIRMA}}\"><form><input></form></body></html>");
            assertThat(ergebnis.html()).contains("data-wenn=\"NAME\"", "href=\"{{EMAIL_LINK}}\"", "src=\"{{LOGO}}\"", "color:{{FARBE}}")
                    .doesNotContain("script", "onclick", "<style", "form", "Titel");
            assertThat(ergebnis.hinweise()).anyMatch(h -> h.contains("Skripte wurden entfernt"))
                    .anyMatch(h -> h.contains("style")).noneMatch(h -> h.contains("{{NAME}}"));
        }

        @Test
        @DisplayName("Zweimal prüfen ändert nichts mehr")
        void stabil() {
            String einmal = EigenesHtmlPruefung.pruefe("<p>{{NAME}} & Söhne</p><a href='{{WEBSITE_LINK}}'>x</a>").html();
            assertThat(EigenesHtmlPruefung.pruefe(einmal).html()).isEqualTo(einmal);
        }

        @Test
        @DisplayName("Hinweise: fehlender Name, unbekannter Platzhalter, unbekanntes data-wenn")
        void hinweise() {
            var hinweise = EigenesHtmlPruefung.pruefe("<p data-wenn=\"QUATSCH\">{{NAMEE}} {{name}}</p>").hinweise();
            assertThat(hinweise).contains("{{NAME}} fehlt: In der Signatur steht dann kein Name.")
                    .anyMatch(h -> h.contains("{{NAMEE}}")).anyMatch(h -> h.contains("QUATSCH"));
        }

        @Test
        @DisplayName("javascript:-Links und nachladendes CSS fliegen raus")
        void gefaehrlich() {
            var ergebnis = EigenesHtmlPruefung.pruefe("<a href=\"javascript:alert(1)\">x</a><a href=\"{{NAME}}\">y</a>"
                    + "<p style=\"color:red;background:url(https://boese.example/x);position:fixed;width:ex\\70ression(1)\">{{NAME}}</p>");
            assertThat(ergebnis.html()).contains("color:red").doesNotContain("javascript", "boese.example", "position", "ression", "href");
            assertThat(ergebnis.hinweise()).isNotEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = { "background:image-set('https://boese.example/x' 1x)", "background:-webkit-image-set('x' 1x)",
                "content:'//boese.example/x'", "background:IMAGE-SET('//boese.example/x' 1x)", "background:image('x')",
                "background:im\\61ge-set('boese.example' 1x)", "background:image-/**/set('boese.example' 1x)" })
        @DisplayName("Auch image-set und Adressen ohne Protokoll laden nichts nach")
        void nachladendesCss(String stil) {
            var ergebnis = EigenesHtmlPruefung.pruefe("<p style=\"color:red;" + stil + "\">{{NAME}}</p><img src=\"data:image/png;base64,AAAA\">");
            assertThat(ergebnis.html()).contains("style=\"color:red;\"", "data:image/png;base64,AAAA").doesNotContain("boese", "set(");
            assertThat(ergebnis.hinweise()).anyMatch(h -> h.contains("Stil-Angaben"));
        }

        @Test
        @DisplayName("{{ NAME }} mit Leerzeichen gilt als {{NAME}} – auch in Links und Bildern")
        void leerzeichenImPlatzhalter() {
            var ergebnis = EigenesHtmlPruefung.pruefe("<p title=\"{{ FIRMA }}\">{{ NAME }}{{&nbsp;MOBIL&nbsp;}}</p><a href=\"{{ EMAIL_LINK }}\">x</a><img src=\"{{ LOGO }}\">");
            assertThat(ergebnis.html()).contains("{{NAME}}{{MOBIL}}", "title=\"{{FIRMA}}\"", "href=\"{{EMAIL_LINK}}\"", "src=\"{{LOGO}}\"");
            assertThat(ergebnis.hinweise()).isEmpty();
            assertThat(fertig(max("<p>{{ NAME }}</p>"))).contains("Max Mustermann");
        }

        @Test
        @DisplayName("Bilder nur über https: http fällt mit Hinweis weg, Links dürfen http bleiben")
        void bildNurHttps() {
            var ergebnis = EigenesHtmlPruefung.pruefe("<p>{{NAME}}</p><img src=\"http://example.com/l.png\"><img src=\"https://example.com/k.png\"><a href=\"http://example.com\">x</a>");
            assertThat(ergebnis.html()).doesNotContain("l.png").contains("https://example.com/k.png", "href=\"http://example.com\"");
            assertThat(ergebnis.hinweise()).singleElement().asString().contains("Bild", "https://", "entfernt");
        }

        @Test
        @DisplayName("Leer und zu groß: verständliche Meldung; eingebettete Bilder zählen nicht zu den 200.000 Zeichen")
        void grenzen() {
            assertThatThrownBy(() -> EigenesHtmlPruefung.pruefe(" ")).isInstanceOf(UngueltigeEingabeException.class);
            assertThatThrownBy(() -> EigenesHtmlPruefung.pruefe("<script>alert(1)</script>")).isInstanceOf(UngueltigeEingabeException.class);
            assertThatThrownBy(() -> EigenesHtmlPruefung.pruefe("<p>" + "x".repeat(200_001) + "</p>"))
                    .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("zu lang");
            assertThatThrownBy(() -> EigenesHtmlPruefung.pruefe("x".repeat(3_000_001))).isInstanceOf(UngueltigeEingabeException.class);
            String bild = "<img src=\"data:image/png;base64," + "AAAA".repeat(100_000) + "\">";
            assertThat(EigenesHtmlPruefung.pruefe("<p>{{NAME}}</p>" + bild).html()).contains("data:image/png");
            assertThatThrownBy(() -> EigenesHtmlPruefung.pruefe("<img src=\"data:image/svg+xml;base64,PHN2Zz4=\">"))
                    .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("Format");
        }
    }
}
