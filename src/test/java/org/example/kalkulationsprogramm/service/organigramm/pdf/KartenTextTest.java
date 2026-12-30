package org.example.kalkulationsprogramm.service.organigramm.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.example.kalkulationsprogramm.service.organigramm.pdf.KartenText.Zeile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Gerechnet mit einer Schrift, in der jedes Zeichen halb so breit wie hoch ist. */
class KartenTextTest {

    private static final KartenText TEXT = new KartenText((text, fett, groesse) -> text.length() * groesse / 2);

    private static List<String> texte(List<Zeile> zeilen) {
        return zeilen.stream().map(Zeile::text).toList();
    }

    @Test
    void passtInEineZeile() {
        List<Zeile> zeilen = TEXT.setze("Max Muster", "Chef", 10, 100, 40);
        assertThat(zeilen).containsExactly(new Zeile("Max Muster", 10, true), new Zeile("Chef", 8, false));
    }

    @Test
    void erstUmbrechen() {
        List<Zeile> zeilen = TEXT.setze("Maximilian Mustermann", null, 10, 60, 40);
        assertThat(zeilen).containsExactly(new Zeile("Maximilian", 10, true), new Zeile("Mustermann", 10, true));
    }

    @Test
    @DisplayName("Dann verkleinern, höchstens bis 70 %")
    void dannVerkleinern() {
        List<Zeile> zeilen = TEXT.setze("Maximilian Mustermann", null, 10, 40, 40);
        assertThat(texte(zeilen)).containsExactly("Maximilian", "Mustermann");
        assertThat(zeilen.getFirst().groesse()).isBetween(7.0, 8.0);
    }

    @Test
    @DisplayName("Dann kürzen mit …, nie breiter als die Karte")
    void dannKuerzen() {
        List<Zeile> zeilen = TEXT.setze("Donaudampfschifffahrtsgesellschaft Kapitän Mustermann", "Werkstattleiterstellvertreter",
                10, 50, 60);
        assertThat(zeilen).allSatisfy(z -> {
            assertThat(z.groesse()).isGreaterThanOrEqualTo(z.fett() ? 7.0 : 5.6);
            assertThat(z.text().length() * z.groesse() / 2).isLessThanOrEqualTo(50);
        });
        assertThat(zeilen.getFirst().text()).endsWith("…");
    }

    @Test
    @DisplayName("Reicht die Höhe nicht, fällt zuerst die zweite Zeile weg, dann die Rolle, nie der Name")
    void wenigHoehe() {
        assertThat(texte(TEXT.setze("Maximilian Mustermann", "Chef", 10, 100, 9))).containsExactly("Maximilian Mustermann");
        assertThat(TEXT.setze("Max Muster", "Chef", 60, 100, 3)).hasSize(1);
    }

    @Test
    void ohneText() {
        assertThat(TEXT.setze("", null, 10, 100, 40)).isEmpty();
        assertThat(texte(TEXT.setze("", "Chef", 10, 100, 40))).containsExactly("Chef");
    }
}
