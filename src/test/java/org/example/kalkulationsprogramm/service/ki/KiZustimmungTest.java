package org.example.kalkulationsprogramm.service.ki;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Zustimmung zu KI-Funktionen mit sensiblen Firmendaten ({@code BWA_AUSLESEN}): gilt genau dem
 * Anbieter, dem zugestimmt wurde. Das Zusammenspiel mit der Anbieter-Wahl prüft {@link KiDienstTest}.
 */
class KiZustimmungTest {

    private EinstellungenImSpeicher speicher;
    private TestAnbieter mistral;
    private TestAnbieter gemini;
    private KiZustimmung zustimmung;

    @BeforeEach
    void setUp() {
        speicher = new EinstellungenImSpeicher();
        mistral = TestAnbieter.mistral();
        gemini = TestAnbieter.gemini();
        zustimmung = new KiZustimmung(List.of(gemini, mistral), speicher.einstellungen);
    }

    @Test
    void ohneZustimmungIstDieFunktionAus() {
        assertThat(zustimmung.ohneZustimmung(KiFunktion.BWA_AUSLESEN, mistral, Optional.empty()))
                .contains(KiFunktion.BWA_AUSLESEN.ohneZustimmungHinweis());
        assertThat(zustimmung.giltFuer(KiFunktion.BWA_AUSLESEN, mistral, Optional.empty())).isFalse();
    }

    @Test
    void zustimmungGiltNurDemZugestimmtenAnbieter() {
        assertThat(zustimmung.ohneZustimmung(KiFunktion.BWA_AUSLESEN, mistral, Optional.of(KiAnbieterTyp.MISTRAL)))
                .isEmpty();
        assertThat(zustimmung.ohneZustimmung(KiFunktion.BWA_AUSLESEN, gemini, Optional.of(KiAnbieterTyp.MISTRAL)))
                .contains("Eingeschaltet war die Funktion für Mistral, jetzt ist Google Gemini gewählt. "
                        + "Bitte für Google Gemini neu einschalten, sonst bleibt sie aus.");
        assertThat(zustimmung.giltFuer(KiFunktion.BWA_AUSLESEN, mistral, Optional.of(KiAnbieterTyp.MISTRAL))).isTrue();
    }

    @Test
    void zustimmenSpeichertDenGeradeGewaehltenAnbieter() {
        speicher.einstellungen.speichereAuswahl(KiAnbieterTyp.MISTRAL, true);

        zustimmung.stimmeZu(KiFunktion.BWA_AUSLESEN, true);
        assertThat(speicher.einstellungen.zugestimmterAnbieter(KiFunktion.BWA_AUSLESEN)).contains(KiAnbieterTyp.MISTRAL);

        zustimmung.stimmeZu(KiFunktion.BWA_AUSLESEN, false);
        assertThat(speicher.einstellungen.zugestimmterAnbieter(KiFunktion.BWA_AUSLESEN)).isEmpty();
    }

    @Test
    void eigeneWahlDerFunktionGehtVorDemStandardAnbieter() {
        speicher.einstellungen.speichereAuswahl(KiAnbieterTyp.MISTRAL, true);
        speicher.einstellungen.speichereFunktionsWahl(KiFunktion.BWA_AUSLESEN,
                new KiFunktionsWahl(KiAnbieterTyp.GEMINI, null));

        zustimmung.stimmeZu(KiFunktion.BWA_AUSLESEN, true);

        assertThat(speicher.einstellungen.zugestimmterAnbieter(KiFunktion.BWA_AUSLESEN)).contains(KiAnbieterTyp.GEMINI);
    }

    @Test
    void funktionOhneZustimmungspflichtLaesstSichNichtEinschalten() {
        assertThatThrownBy(() -> zustimmung.stimmeZu(KiFunktion.DOKUMENT_ANALYSE, true))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
