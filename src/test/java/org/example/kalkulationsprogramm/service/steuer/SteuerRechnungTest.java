package org.example.kalkulationsprogramm.service.steuer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.Steuerart;
import org.junit.jupiter.api.Test;

/** Die eine Rechenquelle fuer Umsatzsteuer auf Ausgangsdokumenten. */
class SteuerRechnungTest {

    private static final BigDecimal REGEL = Steuerart.REGEL.getSatz();
    private static final BigDecimal KLEIN = Steuerart.KLEINUNTERNEHMER.getSatz();

    private static BigDecimal b(String wert) {
        return new BigDecimal(wert);
    }

    @Test
    void rundetDieSteuerKaufmaennischAufCent() {
        assertThat(SteuerRechnung.steuer(b("6430.76"), REGEL)).isEqualByComparingTo("1221.84");
        assertThat(SteuerRechnung.brutto(b("6430.76"), REGEL)).isEqualByComparingTo("7652.60");
    }

    @Test
    void kleinunternehmerHatKeineSteuer() {
        assertThat(SteuerRechnung.steuer(b("3200"), KLEIN)).isEqualByComparingTo("0");
        assertThat(SteuerRechnung.brutto(b("3200"), KLEIN)).isEqualByComparingTo("3200");
        assertThat(SteuerRechnung.nettoAusBrutto(b("3200"), KLEIN)).isEqualByComparingTo("3200");
    }

    @Test
    void rechnetNettoAusBrutto() {
        assertThat(SteuerRechnung.nettoAusBrutto(b("3808"), REGEL)).isEqualByComparingTo("3200.00");
        assertThat(SteuerRechnung.nettoAusBrutto(null, REGEL)).isNull();
    }

    @Test
    void ohneSatzGibtEsNieStillNeunzehnProzent() {
        assertThatThrownBy(() -> SteuerRechnung.brutto(b("100"), null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void steuerartKenntSatzHinweisUndXmlKategorie() {
        assertThat(Steuerart.REGEL.getSatz()).isEqualByComparingTo("0.19");
        assertThat(Steuerart.REGEL.getHinweis()).isNull();
        assertThat(Steuerart.REGEL.getXmlKategorie()).isEqualTo("S");
        assertThat(Steuerart.REGEL.weistSteuerAus()).isTrue();
        assertThat(Steuerart.KLEINUNTERNEHMER.getHinweis())
                .isEqualTo("Steuerfrei als Kleinunternehmer nach § 19 UStG.");
        assertThat(Steuerart.KLEINUNTERNEHMER.getXmlKategorie()).isEqualTo("E");
        assertThat(Steuerart.KLEINUNTERNEHMER.weistSteuerAus()).isFalse();
    }

    @Test
    void liestDieSteuerartAusTextOhneAusnahme() {
        assertThat(Steuerart.ausText("KLEINUNTERNEHMER")).contains(Steuerart.KLEINUNTERNEHMER);
        assertThat(Steuerart.ausText(null)).isEmpty();
        assertThat(Steuerart.ausText("' OR 1=1 --")).isEmpty();
        assertThat(Steuerart.ausText("<script>alert(1)</script>")).isEmpty();
    }
}
