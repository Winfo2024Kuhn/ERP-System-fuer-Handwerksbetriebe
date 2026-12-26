package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Das Signatur-HTML aus Java muss dem bisherigen aus dem Browser gleichen. Vergleichsdaten:
 * {@code signatur/aufbauten.json}, erzeugt mit dem früheren TypeScript-Renderer (signaturVorlagen.ts).
 */
class SignaturHtmlErzeugerTest {

    private static final ObjectMapper JSON = JsonMapper.builderWithJackson2Defaults().build();

    record Fall(String name, SignaturDaten daten, String html) {
        @Override
        public String toString() {
            return name;
        }
    }

    static List<Fall> faelle() throws Exception {
        try (InputStream datei = SignaturHtmlErzeugerTest.class.getResourceAsStream("/signatur/aufbauten.json")) {
            List<Fall> faelle = new ArrayList<>();
            for (JsonNode fall : JSON.readTree(datei)) {
                faelle.add(new Fall(fall.get("fall").asString(),
                        SignaturDatenJson.lese(fall.get("daten").toString()).orElseThrow(), fall.get("html").asString()));
            }
            return faelle;
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("faelle")
    @DisplayName("Gleiches HTML wie der bisherige Renderer")
    void gleichesHtml(Fall fall) {
        assertThat(SignaturHtmlErzeuger.roh(fall.daten())).isEqualTo(fall.html());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("faelle")
    @DisplayName("Fertiges HTML: keine Skripte, Event-Handler oder gefährlichen Links, Text bleibt escaped")
    void fertigesHtmlSicher(Fall fall) {
        Document doc = Jsoup.parseBodyFragment(SignaturHtmlErzeuger.fertig(fall.daten()));
        assertThat(doc.select("script,style,iframe,svg,object")).isEmpty();
        for (Element element : doc.body().getAllElements()) {
            for (Attribute attribut : element.attributes()) {
                assertThat(attribut.getKey()).doesNotStartWith("on").isNotEqualTo("data-wenn");
                assertThat(attribut.getValue().toLowerCase()).doesNotStartWith("javascript:")
                        .doesNotStartWith("data:text").doesNotStartWith("data:image/svg").doesNotContain("boese.example");
            }
        }
    }

    @ParameterizedTest
    @EnumSource(value = SignaturAufbau.class, names = "EIGENES_HTML", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("Aufbau als Vorlage: Platzhalter statt Werte, eingesetzt steht dasselbe drin wie im Aufbau")
    void alsVorlage(SignaturAufbau aufbau) throws Exception {
        SignaturDaten voll = faelle().stream().filter(f -> f.name().equals("voll/" + aufbau.id())).findFirst().orElseThrow().daten();
        String vorlage = SignaturHtmlErzeuger.alsVorlage(voll);
        assertThat(vorlage).contains("{{NAME}}", "{{FIRMA}}", "{{TELEFON_LINK}}", "data-wenn=\"MOBIL\"", "{{FARBE}}", "{{LOGO}}")
                .doesNotContain("Max Mustermann", "0931", "example.com/foto", "Musterstadt");

        String fertig = SignaturHtmlErzeuger.fertig(voll.toBuilder().vorlage("eigenes-html").eigenesHtml(vorlage).build());
        Document ausVorlage = Jsoup.parseBodyFragment(fertig);
        Document ausAufbau = Jsoup.parseBodyFragment(SignaturHtmlErzeuger.fertig(voll));
        assertThat(ausVorlage.text()).isEqualTo(ausAufbau.text());
        assertThat(ausVorlage.select("a").eachAttr("href")).isEqualTo(ausAufbau.select("a").eachAttr("href"));
        assertThat(ausVorlage.select("img").eachAttr("src")).isEqualTo(ausAufbau.select("img").eachAttr("src"));
        assertThat(fertig).doesNotContain("data-wenn", "{{");
    }

    @ParameterizedTest
    @EnumSource(value = SignaturAufbau.class, names = "EIGENES_HTML", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("Aufbau als Vorlage mit wenigen Angaben: leere Teile fallen weg")
    void alsVorlageWenigAngaben(SignaturAufbau aufbau) {
        SignaturDaten nurName = SignaturDaten.leer().toBuilder().vorlage(aufbau.id()).name("Max Mustermann").build();
        String fertig = SignaturHtmlErzeuger.fertig(nurName.toBuilder().vorlage("eigenes-html")
                .eigenesHtml(SignaturHtmlErzeuger.alsVorlage(nurName)).build());
        Document doc = Jsoup.parseBodyFragment(fertig);
        assertThat(doc.text().replace('\u00a0', ' ').strip()).isEqualTo("Max Mustermann");
        assertThat(doc.select("img,a")).isEmpty();
    }

    @Test
    @DisplayName("Unbekannter Aufbau und unbekannte Schrift fallen auf die Grundwerte zurück")
    void unbekannterAufbau() {
        SignaturDaten daten = SignaturDaten.leer().toBuilder().name("Max Mustermann").firma("Mustermann Metallbau GmbH")
                .vorlage("gibt-es-nicht").schriftart("Comic").build();
        assertThat(daten.vorlage()).isEqualTo("klassisch-foto");
        assertThat(SignaturHtmlErzeuger.roh(daten)).contains("font-size:20px").contains("Arial, Helvetica, sans-serif");
    }

    @Test
    @DisplayName("Ganz leere Signatur ergibt leeren Text")
    void leer() {
        assertThat(SignaturHtmlErzeuger.fertig(SignaturDaten.leer().toBuilder().vorlage("schlicht").build())).isEmpty();
        assertThat(SignaturHtmlErzeuger.hatInhalt("<table><tr><td>&nbsp;</td></tr></table>")).isFalse();
        assertThat(SignaturHtmlErzeuger.hatInhalt("<img src=\"https://example.com/a.png\">")).isTrue();
    }
}
