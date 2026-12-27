package org.example.kalkulationsprogramm.service.emailki;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WortabgleichTest {

    @Test
    @DisplayName("Beugung, Umlaute und Groß/Klein zählen als dasselbe Wort")
    void beugung() {
        Wortabgleich text = new Wortabgleich("Wir liefern das Treppengeländer und bringen die Schlüssel mit.");
        assertThat(text.anteil("treppengelaender liefere ich")).isEqualTo(1.0);
        assertThat(text.anteil("Dach streichen")).isZero();
        assertThat(text.anteil("schlüssel mitbringen")).isEqualTo(1.0);
    }

    @Test
    @DisplayName("Der Anfang eines zusammengesetzten Worts reicht, ein zufällig gleicher kurzer Anfang nicht")
    void wortanfang() {
        assertThat(new Wortabgleich("Wir benötigen einen Stromanschluss und Zaunelemente").anteil("strom zaun")).isEqualTo(1.0);
        assertThat(new Wortabgleich("Farbe folgt").anteil("fahren")).isZero();
    }

    @Test
    @DisplayName("Füllwörter zählen nicht; ohne wesentliche Wörter ist der Anteil unbekannt")
    void fuellwoerter() {
        assertThat(Wortabgleich.wesentliche("Ja, das ist dann auch so")).isEmpty();
        assertThat(Wortabgleich.wesentliche("bitte das Geländer streichen")).containsExactly("gelander", "streichen");
        assertThat(new Wortabgleich("Gern.").anteil("ja das ist so")).isNaN();
    }

    @Test
    @DisplayName("Verneinung wird erkannt")
    void verneinung() {
        assertThat(new Wortabgleich("Das geht leider nicht.").verneint()).isTrue();
        assertThat(new Wortabgleich("Wir haben keinen Termin.").verneint()).isTrue();
        assertThat(new Wortabgleich("Das geht.").verneint()).isFalse();
    }
}
