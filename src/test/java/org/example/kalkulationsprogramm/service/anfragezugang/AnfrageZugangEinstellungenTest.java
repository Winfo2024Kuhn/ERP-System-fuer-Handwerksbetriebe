package org.example.kalkulationsprogramm.service.anfragezugang;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class AnfrageZugangEinstellungenTest {

    private static Anfrage anfrage(String titel) {
        Anfrage anfrage = new Anfrage();
        anfrage.setBauvorhaben(titel);
        return anfrage;
    }

    @ParameterizedTest
    @ValueSource(strings = {"Demo-Zugang - Metallbau, 2 bis 5 Mitarbeiter", "Bitte DEMO-ZUGANG", "demo-zugang"})
    void giltFuerTitelMitStichwortOhneGrossKlein(String titel) {
        var einstellungen = new AnfrageZugangEinstellungen("https://zugang.example.com", "geheim", " Demo-Zugang ", "Demo");

        assertThat(einstellungen.giltFuer(anfrage(titel))).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"Neubau Carport", "Demo Zugang"})
    void giltNichtOhneStichwortImTitel(String titel) {
        var einstellungen = new AnfrageZugangEinstellungen("https://zugang.example.com", "geheim", "Demo-Zugang", "Demo");

        assertThat(einstellungen.giltFuer(anfrage(titel))).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"'',geheim,Demo", "https://zugang.example.com,' ',Demo", "https://zugang.example.com,geheim,' '"})
    void fehltEineEinstellungIstDieFunktionAus(String adresse, String schluessel, String stichwort) {
        var einstellungen = new AnfrageZugangEinstellungen(adresse, schluessel, stichwort, "Demo");

        assertThat(einstellungen.giltFuer(anfrage("Demo-Zugang"))).isFalse();
    }

    @Test
    void bezeichnungHatEineVorgabeUndBleibtKurzUndEinzeilig() {
        assertThat(mitBezeichnung(" ")).isEqualTo("Zugang");
        assertThat(mitBezeichnung(null)).isEqualTo("Zugang");
        assertThat(mitBezeichnung("Demo\nX")).isEqualTo("Demo X");
        assertThat(mitBezeichnung("D".repeat(200))).hasSize(40);
    }

    private static String mitBezeichnung(String wert) {
        return new AnfrageZugangEinstellungen("a", "b", "c", wert).bezeichnung();
    }
}
