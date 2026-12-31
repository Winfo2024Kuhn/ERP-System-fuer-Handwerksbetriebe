package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.zeugnis.Erzeugnis.Form;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class ErzeugnisTest {

    private static Erzeugnis von(String text, String abmessung) {
        return Erzeugnis.von(new GespeichertePosition(null, null, PositionsArt.WARE, null, text, null, null, null, null,
                abmessung));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = { "grundiert", "Stahl grundiert 50", "heat treated", "Heat number", "Hebel", "input", "unplated",
            "triangle", "verzinkt abgerundet", "zinc plated", "Oberflaeche verflacht", "Flachkopfschraube M8",
            "Sechskantschraube M10", "hexagon head bolt M10", "Blechschraube 4,2x13", "Rohrschelle", "Sheet 1 of 2",
            "data sheet", "hot rolled flat products", "per square metre", "Winkelschleifer", "roundness", "Schalttafel",
            "pipeline", "Rundschreiben" })
    @DisplayName("Ein Teilwort ist keine Form")
    void keineForm(String text) {
        assertThat(von(text, null).form()).isNull();
    }

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({ "Rundstahl 20,RUND", "Rd. 20,RUND", "RD20,RUND", "Edelstahl rund 20,RUND", "round bar 20,RUND",
            "Rundstahl grundiert,RUND", "HEA 200,HEA", "HEA200,HEA", "HE 200 A,HEA", "HEB 160,HEB", "HEM 100,HEM",
            "IPE200,IPE", "IPE 200,IPE", "INP 80,INP", "UNP 100,UPROFIL", "U-Profil 100,UPROFIL", "Winkelstahl 60x5,WINKEL",
            "Winkel 60x5,WINKEL", "L-Profil 60x5,WINKEL", "equal angles 60x5,WINKEL", "T-Stahl 50,TPROFIL",
            "Flachstahl 50x5,FLACH", "Fl 50x5,FLACH", "Breitflachstahl 200x10,FLACH", "flat bar 50x5,FLACH",
            "Flach grundiert 50x5,FLACH", "Vierkantstahl 20,VIERKANT", "4kt 20,VIERKANT", "Sechskantstahl 20,SECHSKANT",
            "Stahlblech 3x1000x2000,BLECH", "Bleche 3 mm,BLECH", "Blechtafel,BLECH", "steel sheets 3 mm,BLECH",
            "heavy plate 20,BLECH", "Edelstahlrohr 42x2,ROHR", "Rohre 42x2,ROHR", "Rundrohr 42x2,ROHR",
            "RO 60x4,ROHR", "round tube 42x2,ROHR", "square hollow section,ROHR", "Quadratrohr 50x5,QUADRATROHR",
            "Rechteckrohr 60x40x3,RECHTECKROHR", "Vierkantrohr 50x50x3,QUADRATROHR",
            "Vierkantrohr 60x40x3,RECHTECKROHR", "Formrohr 60x40x3,RECHTECKROHR", "Stahlrohr 60x60x5,QUADRATROHR" })
    void form(String text, Form erwartet) {
        assertThat(von(text, null).form()).isEqualTo(erwartet);
    }

    static Stream<Arguments> masse() {
        return Stream.of(Arguments.of("50x5x6.000", List.of("50", "5", "6000")),
                Arguments.of("50 x 5 x 6.000,00 mm", List.of("50", "5", "6000")),
                Arguments.of("3x1.250x2.500", List.of("3", "1250", "2500")),
                Arguments.of("50,000 x 5,000", List.of("50", "5")),
                Arguments.of("50.000 x 5.000", List.of("50", "5")),
                Arguments.of("0.500", List.of("0.5")),
                Arguments.of("42.4x2.0", List.of("42.4", "2")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("masse")
    @DisplayName("Der Punkt vor drei Ziffern trennt Tausender, außer das ergäbe unmögliche Maße")
    void tausenderpunkt(String text, List<String> erwartet) {
        assertThat(von("Material", text).masse()).usingElementComparator(BigDecimal::compareTo)
                .containsExactlyElementsOf(erwartet.stream().map(BigDecimal::new).toList());
        if (text.contains("x")) {
            assertThat(von("Material " + text, null).masse()).as("aus der Bezeichnung")
                    .usingElementComparator(BigDecimal::compareTo)
                    .containsExactlyElementsOf(erwartet.stream().map(BigDecimal::new).toList());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "Stahl grundiert 50", "Rundschreiben 12" })
    void keinMassAusTeilwoertern(String text) {
        assertThat(von(text, null).masse()).isEmpty();
    }
}
