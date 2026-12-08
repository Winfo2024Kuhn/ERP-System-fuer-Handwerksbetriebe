package org.example.kalkulationsprogramm.service.festekosten;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.BwaKontenrahmen;
import org.junit.jupiter.api.Test;

/** Lesbare Namen und „kommt meist schon als Rechnung“ für BWA-Konten (SKR03). */
class BwaKontoNamenTest {

    @Test
    void bekannteSkr03KontenBekommenEinenLesbarenNamen() {
        assertThat(BwaKontoNamen.name("4210", "MIETE", BwaKontenrahmen.SKR03)).isEqualTo("Miete");
        assertThat(BwaKontoNamen.name("4270", "ABGABEN F.BETRIEBL.GENUTZTEN GRUNDBESITZ", BwaKontenrahmen.SKR03))
                .isEqualTo("Grundsteuer & Abgaben fürs Grundstück");
        assertThat(BwaKontoNamen.name("4970", "NEBENKOSTEN DES GELDVERKEHRS", BwaKontenrahmen.SKR03))
                .isEqualTo("Bankgebühren");
        assertThat(BwaKontoNamen.name("2110", "ZINSAUFW.F.KURZFR.VERB.", BwaKontenrahmen.SKR03))
                .isEqualTo("Zinsen für Kredite");
        assertThat(BwaKontoNamen.name("2120", "ZINSAUFWENDUNGEN", BwaKontenrahmen.UNBEKANNT))
                .isEqualTo("Zinsen für Kredite");
    }

    @Test
    void sonstBwaBezeichnungInNormalerSchreibung() {
        assertThat(BwaKontoNamen.name("4396", "STEUERLICH ABZUGSF. VERSPÄTUNGSZUSCHLÄGE", BwaKontenrahmen.SKR03))
                .isEqualTo("Steuerlich Abzugsf. Verspätungszuschläge");
        assertThat(BwaKontoNamen.name("4399", "KFZ-VERSICHERUNGEN", BwaKontenrahmen.SKR03))
                .isEqualTo("Kfz-Versicherungen");
        assertThat(BwaKontoNamen.name("4399", "Schon gemischt", BwaKontenrahmen.SKR03)).isEqualTo("Schon gemischt");
    }

    @Test
    void skr04NutztDieSkr03NamenNicht() {
        assertThat(BwaKontoNamen.name("4210", "UMSATZERLÖSE", BwaKontenrahmen.SKR04)).isEqualTo("Umsatzerlöse");
        assertThat(BwaKontoNamen.meistMitRechnung("4240", BwaKontenrahmen.SKR04)).isFalse();
    }

    @Test
    void ohneBezeichnungKontonummer() {
        assertThat(BwaKontoNamen.name("4399", null, BwaKontenrahmen.SKR03)).isEqualTo("Konto 4399");
        assertThat(BwaKontoNamen.name("4399", "  ", BwaKontenrahmen.SKR03)).isEqualTo("Konto 4399");
    }

    @Test
    void kontenDieMeistSchonAlsRechnungKommen() {
        for (String konto : new String[] { "4240", "4250", "4530", "4540", "4600", "4806", "4920", "4925", "4930",
                "4985", "4805" }) {
            assertThat(BwaKontoNamen.meistMitRechnung(konto, BwaKontenrahmen.SKR03)).as(konto).isTrue();
        }
        assertThat(BwaKontoNamen.meistMitRechnung("4210", BwaKontenrahmen.SKR03)).isFalse();
        assertThat(BwaKontoNamen.meistMitRechnung("4360", BwaKontenrahmen.SKR03)).isFalse();
        assertThat(BwaKontoNamen.meistMitRechnung(null, BwaKontenrahmen.SKR03)).isFalse();
    }

    @Test
    void gutschriftUndPrivatanteilKonten() {
        assertThat(BwaKontoNamen.istGutschriftOderPrivatanteil("8921")).isTrue();
        assertThat(BwaKontoNamen.istGutschriftOderPrivatanteil("89")).isFalse();
        assertThat(BwaKontoNamen.istGutschriftOderPrivatanteil("4360")).isFalse();
        assertThat(BwaKontoNamen.istGutschriftOderPrivatanteil(null)).isFalse();
    }
}
