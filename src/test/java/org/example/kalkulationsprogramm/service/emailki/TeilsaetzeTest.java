package org.example.kalkulationsprogramm.service.emailki;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class TeilsaetzeTest {

    private static final List<String> PUNKTE = List.of("Aufmaß am Dienstag", "Montage am Freitag");

    @Test
    @DisplayName("Fein: jeder Teilsatz gehört dem Punkt, dessen Wörter er enthält")
    void fein() {
        Teilsaetze saetze = Teilsaetze.fein("Das Aufmaß ist am Dienstag, die Montage am Freitag.", PUNKTE);
        assertThat(saetze.zu(0, PUNKTE.get(0), "")).isEqualTo("Das Aufmaß ist am Dienstag");
        assertThat(saetze.zu(1, PUNKTE.get(1), "")).isEqualTo("die Montage am Freitag.");
    }

    @Test
    @DisplayName("Ein Teilsatz ohne Besitzer zählt für seine Nachbarn")
    void nachbarn() {
        Teilsaetze saetze = Teilsaetze.fein("Wir kommen zum Aufmaß. Das passt gut. Die Montage folgt.", PUNKTE);
        assertThat(saetze.zu(0, PUNKTE.get(0), "")).contains("Aufmaß", "Das passt").doesNotContain("Montage");
        assertThat(saetze.zu(1, PUNKTE.get(1), "")).contains("Montage", "Das passt").doesNotContain("Aufmaß");
    }

    @Test
    @DisplayName("Grob: geteilt wird nur zwischen zwei eigenen Sätzen")
    void grob() {
        assertThat(Teilsaetze.grob("Aufmaß und Montage machen wir nicht.", PUNKTE).zu(0, PUNKTE.get(0), "")).contains("nicht");
        assertThat(Teilsaetze.grob("Das Aufmaß machen wir und die Montage machen wir nicht.", PUNKTE).zu(0, PUNKTE.get(0), "")).doesNotContain("nicht");
    }

    @Test
    @DisplayName("Ohne gemeinsame Wörter hilft das Zitat, sonst die gleiche Angabe; sonst bleibt es leer")
    void ohneWoerter() {
        List<String> punkte = List.of("Kommen Dienstag");
        String text = "Bis dann. Am Dienstag sind wir da.";
        assertThat(Teilsaetze.fein(text, punkte).zu(0, punkte.getFirst(), "Am Dienstag sind wir da.")).contains("Dienstag");
        assertThat(Teilsaetze.fein(text, punkte).zu(0, punkte.getFirst(), "")).contains("Dienstag");
        assertThat(Teilsaetze.fein("Alles klar.", punkte).zu(0, punkte.getFirst(), "")).isEmpty();
    }

    @Test
    @DisplayName("Vertauscht ist eine Angabe nur, wenn sie sicher bei einem anderen Punkt steht")
    void vertauscht() {
        assertThat(Teilsaetze.fein("Aufmaß am Freitag, Montage am Dienstag.", PUNKTE).vertauscht(0, PUNKTE.get(0), "")).isTrue();
        assertThat(Teilsaetze.fein("Aufmaß am Dienstag, Montage am Freitag.", PUNKTE).vertauscht(0, PUNKTE.get(0), "")).isFalse();
        List<String> punkte = List.of("Zaun 10 m", "Zaun kostet 500 €", "Farbe grau");
        assertThat(Teilsaetze.fein("Für 500 € bekommen Sie den Zaun, Farbe grau, 10 m lang.", punkte).vertauscht(0, punkte.getFirst(), "")).isFalse();
    }

    @Test
    @DisplayName("Ein Punkt mit mehreren Terminen wird geteilt, Zusätze bleiben beim Termin")
    void teilpunkte() {
        assertThat(Teilsaetze.teilpunkte("Aufmaß Dienstag, 8 Uhr, Montage Donnerstag, 10 Uhr."))
                .containsExactly("Aufmaß Dienstag 8 Uhr", "Montage Donnerstag 10 Uhr.");
        assertThat(Teilsaetze.teilpunkte("Am Dienstag, den 15.1., Aufmaß und am Donnerstag Montage")).hasSize(2);
        assertThat(Teilsaetze.teilpunkte("Montage Mo oder Di, bitte Strom bereitstellen.")).containsExactly("Montage Mo oder Di, bitte Strom bereitstellen.");
        assertThat(Teilsaetze.teilpunkte("Schrauben, Dübel und Leiter mitbringen")).hasSize(1);
    }

    @Test
    @DisplayName("Sehr viele Teilsätze bremsen nicht")
    void laufzeit() {
        String viele = "a, ".repeat(8_000);
        String mitWoertern = "Zaun 5 m, ".repeat(3_000);
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
            Vollstaendigkeit.fehlende(List.of("Zaun streichen", "Montage nicht am Dienstag"), Map.of(), viele);
            Vollstaendigkeit.fehlende(List.of(viele, mitWoertern), Map.of(), viele + mitWoertern);
        });
    }
}
