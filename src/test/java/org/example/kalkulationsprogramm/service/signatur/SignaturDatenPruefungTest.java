package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SignaturDatenPruefungTest {

    private static final SignaturDaten GUT = SignaturDaten.builder().firma("Mustermann Metallbau GmbH").build();

    @Test
    @DisplayName("Textfelder bis 300, Kleingedrucktes bis 2.000 Zeichen")
    void laengen() {
        assertThat(SignaturDatenPruefung.grenzen(GUT.toBuilder().slogan("x".repeat(300)).zusatz("x".repeat(2000)).build())).isNotNull();
        assertThatThrownBy(() -> SignaturDatenPruefung.grenzen(GUT.toBuilder().slogan("x".repeat(301)).build()))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("Slogan ist zu lang");
        assertThatThrownBy(() -> SignaturDatenPruefung.grenzen(GUT.toBuilder().zusatz("x".repeat(2001)).build()))
                .hasMessageContaining("Kleingedruckte");
        assertThatThrownBy(() -> SignaturDatenPruefung.grenzen(null)).isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    @DisplayName("Bild über 1 MB: verständliche Meldung")
    void bildZuGross() {
        String gross = "data:image/png;base64," + Base64.getEncoder().encodeToString(new byte[1024 * 1024 + 10]);
        assertThatThrownBy(() -> SignaturDatenPruefung.grenzen(GUT.toBuilder().logoUrl(gross).build()))
                .hasMessageContaining("Logo").hasMessageContaining("1 MB");
    }

    @ParameterizedTest
    @ValueSource(strings = { "data:image/svg+xml;base64,PHN2Zz4=", "data:text/html;base64,PGI+", "javascript:alert(1)", "bild.png" })
    @DisplayName("Nur echte Bilder und Links")
    void bildArt(String bild) {
        assertThatThrownBy(() -> SignaturDatenPruefung.grenzen(GUT.toBuilder().fotoUrl(bild).build())).hasMessageContaining("Foto");
        assertThatThrownBy(() -> SignaturDatenPruefung.person(new SignaturPerson(null, null, null, null, null, null, bild)))
                .hasMessageContaining("Foto");
    }

    @Test
    @DisplayName("Bild-Link ohne Verschlüsselung (http): eigene Meldung mit Ausweg")
    void bildUeberHttp() {
        assertThatThrownBy(() -> SignaturDatenPruefung.grenzen(GUT.toBuilder().logoUrl("http://example.com/l.png").build()))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("Logo").hasMessageContaining("nicht http://");
        assertThat(SignaturDatenPruefung.grenzen(GUT.toBuilder().logoUrl("https://example.com/l.png").build()).logoUrl()).isNotEmpty();
    }

    @Test
    @DisplayName("Beim Speichern: kein javascript:-Link, eigenes HTML nicht leer und bereinigt")
    void speichern() {
        assertThatThrownBy(() -> SignaturDatenPruefung.zumSpeichern(GUT.toBuilder().website("javascript:alert(1)").build()))
                .hasMessageContaining("Website");
        assertThatThrownBy(() -> SignaturDatenPruefung.zumSpeichern(GUT.toBuilder().vorlage("eigenes-html").eigenesHtml(" ").build()))
                .hasMessageContaining("Eigenes HTML");
        SignaturDaten d = SignaturDatenPruefung.zumSpeichern(GUT.toBuilder().vorlage("eigenes-html")
                .eigenesHtml("<p onclick=\"x()\">{{NAME}}</p><script>alert(1)</script>").akzentfarbe("red;}").build());
        assertThat(d.eigenesHtml()).isEqualTo("<p>{{NAME}}</p>");
        assertThat(d.akzentfarbe()).isEqualTo(SignaturDaten.STANDARD_AKZENTFARBE);
    }

    @Test
    @DisplayName("Ein anderer Aufbau behält das eigene HTML für später")
    void eigenesHtmlBleibtGespeichert() {
        assertThat(SignaturDatenPruefung.zumSpeichern(GUT.toBuilder().vorlage("kompakt").eigenesHtml("<p>{{NAME}}</p>").build())
                .eigenesHtml()).isEqualTo("<p>{{NAME}}</p>");
    }

    @Test
    @DisplayName("Person: Leerraum weg, null bleibt null")
    void person() {
        assertThat(SignaturDatenPruefung.person(new SignaturPerson(" Max ", null, "", null, null, null, null)))
                .isEqualTo(new SignaturPerson("Max", null, "", null, null, null, null));
        assertThatThrownBy(() -> SignaturDatenPruefung.person(new SignaturPerson("x".repeat(301), null, null, null, null, null, null)))
                .hasMessageContaining("Name ist zu lang");
    }
}
