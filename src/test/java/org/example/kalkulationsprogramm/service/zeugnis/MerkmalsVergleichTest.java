package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.zeugnis.MerkmalsVergleich.Grad;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MerkmalsVergleichTest {

    static GespeichertePosition p(String nummer, String text, String werkstoff, String charge, String abmessung) {
        return new GespeichertePosition(null, null, PositionsArt.WARE, nummer, text, BigDecimal.TEN, "Stk", werkstoff,
                charge, abmessung);
    }

    private static Grad grad(GespeichertePosition a, GespeichertePosition b) {
        Grad hin = MerkmalsVergleich.vergleiche(a, b).grad();
        assertThat(MerkmalsVergleich.vergleiche(b, a).grad()).as("andersherum").isEqualTo(hin);
        return hin;
    }

    @Test
    @DisplayName("Gleiche Charge gewinnt, auch bei anderer Artikelnummer des Herstellers")
    void charge() {
        assertThat(grad(p("H-99", "Flachstahl", "S235JR", "A 12345", "50x5"),
                p("4711", "Fl 50x5 S235JR+AR", null, "a12345", null))).isEqualTo(Grad.CHARGE);
        assertThat(grad(p(null, "Flachstahl", null, "123456", null),
                p(null, "Flachstahl", null, "123456, 998877", null))).isEqualTo(Grad.CHARGE);
    }

    @Test
    @DisplayName("Gleiche Schmelze, andere Abmessung: höchstens ein Vorschlag")
    void gleicheChargeAndereAbmessung() {
        assertThat(grad(p(null, "Flachstahl", "S235JR", "123456", "50x5"),
                p(null, "Flachstahl", "S235JR", "123456", "60x5"))).isEqualTo(Grad.AEHNLICH);
        assertThat(grad(p(null, "Flachstahl", "S235JR", "123456", "50x5"),
                p(null, "Flachstahl", "S355J2", "123456", "60x5"))).isEqualTo(Grad.WIDERSPRUCH);
    }

    @ParameterizedTest(name = "{0} {1} = {2}")
    @CsvSource({ "Winkel,60x60x5,60x5", "Winkelstahl,50x50x5,50x5x6000", "Winkel,60x60x5x6.000,60x5", "Winkel,60x60,60x60x5",
            "Quadratrohr,50x50x5,50x5", "Quadratrohr,50x50x5x6000,50x50x5", "T-Stahl,50x50x6,50x6", "Vierkantstahl,20x20,20",
            "Vierkantstahl,20x20x3000,20", "Flachstahl,50x5x6.000,50x5x6000", "Rundstahl,20x6000,20" })
    void gleicheMasseAndersGeschrieben(String form, String a, String b) {
        assertThat(grad(p(null, form, "S235JR", null, a), p(null, form, "S235JR", null, b))).isEqualTo(Grad.ERZEUGNIS);
    }

    @ParameterizedTest(name = "{0} {1} / {2}")
    @CsvSource({ "Winkel,60x60x5,60x40x5", "Winkel,60x40x5,60x5", "Winkel,60x60x5,60x60x6", "Quadratrohr,50x50x5,50x4",
            "Flachstahl,50x50x5,50x5", "Flachstahl,50x50,50x5", "Blech,1000x1000x5,1000x5", "Rechteckrohr,60x40x3,60x3" })
    void normalisierenSetztNichtsFalschesGleich(String form, String a, String b) {
        assertThat(grad(p(null, form, "S235JR", null, a), p(null, form, "S235JR", null, b)))
                .isEqualTo(Grad.WIDERSPRUCH);
    }

    @Test
    @DisplayName("Andere Länge: dasselbe Material, aber nicht sicher dieselbe Position")
    void andereLaenge() {
        assertThat(grad(p(null, "Flachstahl", "S235JR", null, "50x5x3000"),
                p(null, "Flachstahl", "S235JR", null, "50x5x6000"))).isEqualTo(Grad.AEHNLICH);
        assertThat(grad(p(null, "Flachstahl", "S235JR", "123456", "50x5x3000"),
                p(null, "Flachstahl", "S235JR", "123456", "50x5x6000"))).isEqualTo(Grad.CHARGE);
    }

    @Test
    @DisplayName("Rundes und eckiges Rohr: 60x60x5 ist nicht 60x5")
    void rohr() {
        assertThat(grad(p(null, "Rohr", "S235JR", null, "60x60x5"), p(null, "Rohr", "S235JR", null, "60x5")))
                .isNotIn(Grad.ERZEUGNIS, Grad.CHARGE);
        assertThat(grad(p(null, "Stahl 60x60x5", "S235JR", null, null), p(null, "Winkel 60x5", "S235JR", null, null)))
                .as("Form fehlt auf einer Seite").isEqualTo(Grad.AEHNLICH);
    }

    @ParameterizedTest(name = "{0} / {1}")
    @CsvSource({ "50x5,150x5", "50x5,50x6", "50 x 5 mm,60x5", "20,25" })
    void andereAbmessungWiderspricht(String a, String b) {
        assertThat(grad(p(null, "Rundstahl", "S235JR", null, a), p(null, "Rundstahl", "S235JR", null, b)))
                .isEqualTo(Grad.WIDERSPRUCH);
    }

    @ParameterizedTest(name = "{0} / {1}")
    @CsvSource(delimiter = '|', value = { "50x5|50 x 5 mm", "50x5|50,0 x 5,0", "50x5|50x5x6000", "Ø 20|20",
            "60x40x3|40 x 60 x 3", "50×5|50*5" })
    void gleicheAbmessungInAndererSchreibweise(String a, String b) {
        assertThat(grad(p(null, "Stahl Rohr", "S235JR", null, a), p(null, "Rohr", "S235JR", null, b)))
                .isEqualTo(Grad.ERZEUGNIS);
    }

    @ParameterizedTest(name = "{0} / {1}")
    @CsvSource({ "S235JR,S235JR+AR", "S235,S235JR", "1.4301,1.4301 / X5CrNi18-10", "s 235 jr,S235JR" })
    void gleicherWerkstoff(String a, String b) {
        assertThat(grad(p(null, "Flachstahl", a, null, "50x5"), p(null, "Flachstahl", b, null, "50x5")))
                .isEqualTo(Grad.ERZEUGNIS);
    }

    @Test
    void andererWerkstoffWiderspricht() {
        assertThat(grad(p(null, "Flachstahl", "S235JR", null, "50x5"), p(null, "Flachstahl", "S355J2", null, "50x5")))
                .isEqualTo(Grad.WIDERSPRUCH);
        assertThat(grad(p(null, "Flachstahl", "1.4301", null, "50x5"), p(null, "Flachstahl", "1.4571", null, "50x5")))
                .isEqualTo(Grad.WIDERSPRUCH);
    }

    @Test
    @DisplayName("Nummer und Name desselben Werkstoffs widersprechen sich nicht, reichen aber nicht für Automatik")
    void werkstoffnummerGegenName() {
        assertThat(grad(p(null, "Flachstahl", "1.4301", null, "50x5"),
                p(null, "Flachstahl", "X5CrNi18-10", null, "50x5"))).isEqualTo(Grad.AEHNLICH);
    }

    @Test
    @DisplayName("Merkmale stehen oft nur in der Bezeichnung")
    void ausDerBezeichnung() {
        assertThat(grad(p(null, "Flat bar / Flachstahl EN 10058", "S235JR", "887766", "50x5"),
                p("4711", "Flachstahl 50x5 S235JR L=6m", null, null, null))).isEqualTo(Grad.ERZEUGNIS);
        assertThat(grad(p(null, "Rundstahl", "S235JR", null, "20"),
                p(null, "Rd. 20 S235JR", null, null, null))).isEqualTo(Grad.ERZEUGNIS);
        assertThat(grad(p(null, "HEA 200 S235JR", null, null, null),
                p(null, "HEA 160 S235JR", null, null, null))).isEqualTo(Grad.WIDERSPRUCH);
        assertThat(grad(p(null, "Flachstahl 50x5", "S235JR", null, null),
                p(null, "Rechteckrohr 50x5", "S235JR", null, null))).isEqualTo(Grad.WIDERSPRUCH);
    }

    @Test
    void artikelnummer() {
        assertThat(grad(p("4711", "Material", null, null, null), p("4711", "Flachstahl 50x5", null, null, null)))
                .isEqualTo(Grad.ARTIKELNUMMER);
        assertThat(grad(p("4711", "Flachstahl 50x5 S235JR", null, null, null),
                p("4712", "Flachstahl 50x5 S235JR", null, null, null))).isEqualTo(Grad.WIDERSPRUCH);
    }

    @Test
    void andereChargeWiderspricht() {
        assertThat(grad(p(null, "Flachstahl", "S235JR", "111111", "50x5"),
                p(null, "Flachstahl", "S235JR", "222222", "50x5"))).isEqualTo(Grad.WIDERSPRUCH);
    }

    @Test
    void nichtsGemeinsames() {
        assertThat(grad(p(null, "Werkstoffzeugnis", null, null, null), p(null, "Schrauben M8", null, null, null)))
                .isEqualTo(Grad.NICHTS);
        assertThat(grad(p(null, "Flachstahl", "S235JR", null, null), p(null, "Flachstahl 50x5 S235JR", null, null, null)))
                .isEqualTo(Grad.AEHNLICH);
    }

    @Test
    @DisplayName("Lange Fremdtexte bremsen nicht")
    void langeTexte() {
        String lang = "1x".repeat(5000) + " 1,".repeat(5000);
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(2),
                () -> MerkmalsVergleich.vergleiche(p(lang, lang, lang, lang, lang), p(null, lang, null, null, null)));
    }
}
