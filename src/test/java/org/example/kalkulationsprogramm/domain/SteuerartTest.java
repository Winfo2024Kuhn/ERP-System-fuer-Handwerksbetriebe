package org.example.kalkulationsprogramm.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Feste Angaben je Steuerart, die auf Papier und in der E-Rechnung landen. */
class SteuerartTest {

    @Test
    void bauleistungHatKeineSteuerAberDenPflichtsatz() {
        assertThat(Steuerart.BAULEISTUNG_13B.getSatz()).isEqualByComparingTo("0");
        assertThat(Steuerart.BAULEISTUNG_13B.weistSteuerAus()).isFalse();
        assertThat(Steuerart.BAULEISTUNG_13B.getXmlKategorie()).isEqualTo("AE");
        assertThat(Steuerart.BAULEISTUNG_13B.getHinweis())
                .isEqualTo("Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).");
    }

    @Test
    void bezeichnungNenntDenSatzOderWarumKeineSteuerDraufsteht() {
        assertThat(Steuerart.REGEL.bezeichnung("19 %")).isEqualTo("19 %");
        assertThat(Steuerart.KLEINUNTERNEHMER.bezeichnung("0 %")).isEqualTo("keine (Kleinunternehmer)");
        assertThat(Steuerart.BAULEISTUNG_13B.bezeichnung("0 %")).isEqualTo("keine (Bauleistung § 13b)");
    }

    @Test
    void firmeneinstellungErgibtNieBauleistung() {
        assertThat(Steuerart.fuerEinstellung(false)).isEqualTo(Steuerart.REGEL);
        assertThat(Steuerart.fuerEinstellung(true)).isEqualTo(Steuerart.KLEINUNTERNEHMER);
    }
}
