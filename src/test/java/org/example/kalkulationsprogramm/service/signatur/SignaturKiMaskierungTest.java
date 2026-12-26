package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Was die KI vom HTML zu sehen bekommt und dass danach jedes Zeichen wieder an seiner Stelle steht. */
class SignaturKiMaskierungTest {

    private static final SignaturDaten DATEN = SignaturDaten.builder().firma("Mustermann Metallbau GmbH")
            .telefon("0931 123456").adresse("Musterstraße 1, 12345 Musterstadt").slogan("Name")
            .zusatz("Amtsgericht Musterstadt · HRB 4711\nUSt-IdNr. DE123456789").build();

    private final SignaturKiMaskierung maskierung = new SignaturKiMaskierung("01234567", DATEN);

    private String maskiere(String html) {
        return maskierung.maskiere(html);
    }

    /** Hin und zurück ergibt genau das Ausgangs-HTML. */
    private void unveraendertZurueck(String html, String maskiert) {
        Set<String> hinweise = new LinkedHashSet<>();
        assertThat(maskierung.zurueck(maskiert, "", hinweise)).isEqualTo(EigenesHtmlEinsetzer.lese(html).body().html());
        assertThat(hinweise).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "<p>Musterstraße 1<br>12345 Musterstadt</p>|Musterstr|12345|Musterstadt",
            "<p>Musterstraße&nbsp;1 · 12345&nbsp;Musterstadt</p>|Musterstr|12345|Musterstadt",
            "<p>Ruf an: 0931&nbsp;123456</p>|0931|123456|3456",
            "<p>Ruf an: 0931·123456</p>|0931|123456|3456",
            "<p>Ruf an: 0931 – 12 34 57</p>|0931|34|57",
            "<p>Ruf an: +49 (0)931 / 99 88-77</p>|49|931|77",
            "<p>Ruf an: 49 931 998877</p>|49|931|998877",
            "<p>MUSTERMANN METALLBAU GMBH</p>|MUSTERMANN|METALLBAU|GMBH",
            "<p>Mustermann⏎   Metallbau GmbH</p>|Mustermann|Metallbau|GmbH",
            "<p>HRB 4711, USt-Id: DE123456789</p>|4711|DE123|HRB",
            "<p>IBAN DE02 1203 0000 0000 2020 51</p>|DE02|1203|51",
            "<p>büro@müller-beispiel.example</p>|büro|müller|example" })
    @DisplayName("Andere Schreibweisen derselben Angabe erreichen die KI nicht und kommen zeichengenau zurück")
    void schreibweisen(String zeile, String a, String b, String c) {
        String html = zeile.replace('⏎', '\n');
        String maskiert = maskiere(html);
        assertThat(maskiert.replace("01234567", "")).doesNotContain(a, b, c);
        unveraendertZurueck(html, maskiert);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<p>{{NAME}} {{ NAME }}</p>",
            "<p align=\"center\" data-wenn=\"NAME\">Öffnungszeiten 8–17 Uhr, 2 Meister, Vorname und Namensschild</p>",
            "<p title=\"Termin\">Gegründet 1998 – 25 Jahre Erfahrung</p>" })
    @DisplayName("Platzhalter, Struktur und normaler Text bleiben lesbar")
    void normalerText(String html) {
        assertThat(maskiere(html)).isEqualTo(EigenesHtmlEinsetzer.lese(html).body().html());
    }

    @Test
    @DisplayName("Unbekannte Klammern sind kein Versteck für Firmenangaben")
    void falscherPlatzhalter() {
        assertThat(maskiere("<p>{{Mustermann Metallbau GmbH}}</p>")).doesNotContain("Metallbau");
    }

    @ParameterizedTest
    @ValueSource(strings = { "{{x", "{{x}", "{{Mustermann" })
    @DisplayName("Firmenname, der wie ein halber Platzhalter aussieht, bringt nichts durcheinander")
    void firmaMitKlammern(String firma) {
        SignaturKiMaskierung m = new SignaturKiMaskierung("01234567", SignaturDaten.builder().firma(firma).build());
        String html = "<p>Bei " + firma + " arbeiten</p>";
        String maskiert = m.maskiere(html);
        assertThat(maskiert).doesNotContain(firma);
        assertThat(m.zurueck(maskiert, "", new LinkedHashSet<>())).isEqualTo(html);
    }

    @ParameterizedTest
    @ValueSource(strings = { "Maßwerk Muster", "MASSWERK MUSTER", "MAẞWERK MUSTER", "Masswerk Muster" })
    @DisplayName("ß, ẞ und SS gelten als gleich")
    void scharfesS(String schreibweise) {
        for (String firma : List.of("Maßwerk Muster", "Masswerk Muster")) {
            SignaturKiMaskierung m = new SignaturKiMaskierung("01234567", SignaturDaten.builder().firma(firma).build());
            assertThat(m.maskiere("<p>" + schreibweise + "</p>")).isEqualTo("<p>[[01234567-1]]</p>");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "ß", "ẞ", "ss", "Maß ", "a ", "a\u00A0", "a-", "- ", "1 ", "0-", "1·", ". ", "a, ", "0 (", "S" })
    @DisplayName("Lange, fast passende Angaben: kein Zurückgehen, egal welches Feld")
    void fastPassend(String stueck) {
        String angabe = stueck.repeat(150 / stueck.length());
        SignaturDaten daten = SignaturDaten.builder().firma(angabe + "x").telefon(angabe + "7").adresse(angabe + "y")
                .slogan(angabe + "z").zusatz((angabe + "x\n").repeat(5)).build();
        String html = "<p>" + (angabe + "q ").repeat(100) + "</p>";
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> new SignaturKiMaskierung("01234567", daten).maskiere(html));
    }

    @Test
    @DisplayName("Adressen in cite sind Adressen: raus und zurück")
    void zitat() {
        String html = "<blockquote cite=\"https://mustermann.example/lob\">Gut</blockquote>";
        assertThat(maskiere(html)).doesNotContain("mustermann");
        unveraendertZurueck(html, maskiere(html));
    }

    @ParameterizedTest
    @ValueSource(strings = { "x", "0", "0 ", "+", "a@", "a.", "{{", "Mustermann ", "[[01234567-", "1 ", "DE12" })
    @DisplayName("200.000 Zeichen am Stück bremsen nicht")
    void langeLaeufe(String stueck) {
        String html = "<p>" + stueck.repeat(200_000 / stueck.length()) + "</p>";
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            String maskiert = maskiere(html);
            maskierung.zurueck(maskiert, "", new LinkedHashSet<>());
            EigenesHtmlPruefung.pruefe(html.substring(0, 190_000));
        });
    }
}
