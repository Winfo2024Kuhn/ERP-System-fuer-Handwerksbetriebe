package org.example.kalkulationsprogramm.service.emailki;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class VollstaendigkeitTest {

    private static List<String> fehlende(String punkt, String zitat, String ergebnis) {
        return Vollstaendigkeit.fehlende(List.of(punkt), zitat == null ? Map.of() : Map.of(1, zitat), ergebnis);
    }

    private static List<String> von(String ergebnis, String... punkte) {
        return Vollstaendigkeit.fehlende(List.of(punkte), Map.of(), ergebnis);
    }

    @Test
    @DisplayName("B7: Verneinung zählt je Satz, nicht für die ganze Mail")
    void verneinungJeSatz() {
        String[] punkte = {"Wir können Dienstag nicht kommen.", "Zaun streichen wir nicht."};
        assertThat(von("Am Dienstag können wir leider nicht kommen. Den Zaun streichen wir.", punkte)).containsExactly(punkte[1]);
        assertThat(von("Am Dienstag können wir nicht kommen und den Zaun streichen wir.", punkte)).containsExactly(punkte[1]);
        assertThat(von("Am Dienstag können wir kommen. Den Zaun streichen wir nicht.", punkte)).containsExactly(punkte[0]);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Den Zaun streichen wir nicht. Am Dienstag können wir leider nicht kommen.",
            "Am Dienstag kommen und den Zaun streichen können wir leider nicht.", "Wir können weder am Dienstag kommen noch den Zaun streichen.",
            "Wir können am Dienstag leider nicht kommen und auch den Zaun nicht streichen.",
            "Wir wollten am Dienstag kommen. Das geht leider nicht. Den Zaun, den Sie erwähnen, streichen wir ebenfalls nicht.",
            "Dienstag kommen, Zaun streichen: Beides ist leider nicht möglich."})
    @DisplayName("B7: Umstellen und Verbinden der Sätze ist kein Verlust")
    void verneinungGegenprobe(String ergebnis) {
        assertThat(von(ergebnis, "Wir können Dienstag nicht kommen.", "Zaun streichen wir nicht.")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Das Aufmaß machen wir am Freitag. Die Montage ist am Dienstag.",
            "Das Aufmaß ist am Freitag, die Montage am Dienstag.", "Das Aufmaß ist am Freitag und die Montage am Dienstag."})
    @DisplayName("B7: vertauschte Tage fallen auf")
    void vertauschteTage(String ergebnis) {
        assertThat(von(ergebnis, "Aufmaß am Dienstag.", "Montage am Freitag.")).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Die Montage ist am Freitag. Das Aufmaß machen wir am Dienstag.", "Am Dienstag machen wir das Aufmaß und am Freitag die Montage.",
            "Wir kommen zum Aufmaß. Das passt am Dienstag gut. Die Montage folgt am Freitag.", "Am Dienstag, gleich morgens, kommt das Aufmaß, am Freitag die Montage.",
            "Zuerst das Aufmaß, und zwar am Dienstag; die Montage dann am Freitag."})
    @DisplayName("B7: richtig zugeordnete Tage in anderer Reihenfolge sind vollständig")
    void tageGegenprobe(String ergebnis) {
        assertThat(von(ergebnis, "Aufmaß am Dienstag.", "Montage am Freitag.")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Das Aufmaß ist am Donnerstag um 10 Uhr, die Montage am Dienstag um 8 Uhr.", "Montage Dienstag 8 Uhr und Aufmaß Donnerstag 10 Uhr.",
            "Am Donnerstag um 10 Uhr kommen wir zum Aufmaß. Am Dienstag um 8 Uhr folgt die Montage."})
    @DisplayName("Vertauschte Termine in einem einzigen Punkt fallen auf")
    void vertauschtImPunkt(String ergebnis) {
        assertThat(von(ergebnis, "Aufmaß Dienstag 8 Uhr, Montage Donnerstag 10 Uhr.")).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Das Aufmaß ist am Dienstag um 8 Uhr, die Montage am Donnerstag um 10 Uhr.",
            "Am Dienstag um 8 Uhr kommen wir zum Aufmaß und am Donnerstag um 10 Uhr zur Montage.",
            "Die Montage ist am Donnerstag um 10 Uhr, vorher kommen wir am Dienstag um 8 Uhr zum Aufmaß.",
            "Wir kommen am Dienstag um 8 Uhr und am Donnerstag um 10 Uhr, zuerst zum Aufmaß, dann zur Montage.",
            "Aufmaß und Montage sind am Dienstag um 8 Uhr sowie am Donnerstag um 10 Uhr."})
    @DisplayName("Richtig zugeordnete Termine aus einem Punkt sind vollständig")
    void imPunktGegenprobe(String ergebnis) {
        assertThat(von(ergebnis, "Aufmaß Dienstag 8 Uhr, Montage Donnerstag 10 Uhr.")).isEmpty();
    }

    @Test
    @DisplayName("„Montage“ ist kein Montag")
    void montageIstKeinWochentag() {
        assertThat(von("Wir montieren am Freitag.", "Montieren am Freitag, Montage")).isEmpty();
        assertThat(von("Die Montage ist fertig, wir kommen Freitag.", "Montag kommen")).hasSize(1);
    }

    @Test
    @DisplayName("B7: mehrere Angaben zu einem Punkt dürfen auf Teilsätze verteilt sein")
    void verteilteAngaben() {
        assertThat(von("Der Zaun bekommt 2 Tore und ist 10 m lang.", "Zaun 10 m", "2 Tore")).isEmpty();
        assertThat(von("Der Zaun ist 5 m lang, das Tor 10 m.", "Zaun 10 m", "Tor 5 m")).hasSize(2);
    }

    @Test
    @DisplayName("Ein echtes Zitat belegt auch einen ganz anders gesagten Punkt")
    void zitatBelegt() {
        assertThat(fehlende("Passt so.", "Damit sind wir einverstanden", "Damit sind wir\u00a0einverstanden.")).isEmpty();
    }

    @Test
    @DisplayName("Ein erfundenes Zitat zählt nicht")
    void erfundenesZitat() {
        assertThat(fehlende("Bitte Schlüssel beim Nachbarn abgeben", "Bitte geben Sie den Schlüssel ab", "Wir kommen gern vorbei."))
                .containsExactly("Bitte Schlüssel beim Nachbarn abgeben");
    }

    @Test
    @DisplayName("Ein echtes, aber völlig fremdes Zitat zählt nicht")
    void fremdesZitat() {
        assertThat(fehlende("Bitte Schlüssel beim Nachbarn abgeben", "Wir kommen gern vorbei", "Wir kommen gern vorbei.")).hasSize(1);
    }

    @Test
    @DisplayName("Ohne Zitat reicht es, wenn die wesentlichen Wörter im Ergebnis stehen")
    void wortRueckfall() {
        assertThat(fehlende("schlüssel bitte beim nachbarn abgeben", null, "Bitte geben Sie die Schlüssel beim Nachbarn ab. Abgeben geht immer.")).isEmpty();
    }

    @Test
    @DisplayName("Die Zahl muss trotz Zitat stimmen")
    void harteAngabe() {
        assertThat(fehlende("Wir kommen um 8 Uhr", "Wir kommen um 9 Uhr", "Wir kommen um 9 Uhr.")).hasSize(1);
    }

    @Test
    @DisplayName("Eine verlorene Verneinung ist ein verlorener Punkt")
    void verneinung() {
        assertThat(fehlende("Am Montag können wir nicht liefern", "Am Montag können wir liefern", "Am Montag können wir liefern.")).hasSize(1);
        assertThat(fehlende("Am Montag können wir nicht liefern", null, "Am Montag können wir leider keine Lieferung machen, liefern geht später.")).isEmpty();
    }
}
