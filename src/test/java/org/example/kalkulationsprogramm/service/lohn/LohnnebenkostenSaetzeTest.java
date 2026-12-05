package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Gewerk;
import org.junit.jupiter.api.Test;

/**
 * Arbeitgeberanteil Sozialversicherung und BG-Beitrag – dieselben Regeln für Stundensatz-Rechner
 * und Erfolgsanalyse.
 */
class LohnnebenkostenSaetzeTest {

    /** KV 14,6 / PV 3,4 / RV 18,6 / AV 2,6 gesamt, U1 1,0, U2 0,5, Insolvenz 0,06; Minijob 13/15/2. */
    private static SvSaetze saetze() {
        return new SvSaetze(bd("14.6"), bd("3.4"), bd("18.6"), bd("2.6"),
                bd("13"), bd("15"), bd("2"), bd("1.0"), bd("0.5"), bd("0.06"));
    }

    private static BigDecimal bd(String wert) {
        return new BigDecimal(wert);
    }

    @Test
    void regulaerZahltHalbeGesamtsaetzePlusHalbenZusatzbeitragUndUmlagen() {
        LohnnebenkostenSaetze s = new LohnnebenkostenSaetze(saetze(), BigDecimal.ZERO);

        // 7,3 + 1,7 + 9,3 + 1,3 + 0,85 (Zusatz 1,7 / 2) + 1,0 + 0,5 + 0,06 = 22,01 %
        assertThat(s.agAnteilSv(bd("1000.00"), Beschaeftigungsart.REGULAER, bd("1.7")))
                .isEqualByComparingTo("220.10");
    }

    @Test
    void ohneBeschaeftigungsartGiltRegulaerOhneKrankenkasseKeinZusatz() {
        LohnnebenkostenSaetze s = new LohnnebenkostenSaetze(saetze(), BigDecimal.ZERO);

        assertThat(s.agAnteilSv(bd("1000.00"), null, null)).isEqualByComparingTo("211.60");
    }

    @Test
    void minijobZahltPauschalenUndUmlagen() {
        LohnnebenkostenSaetze s = new LohnnebenkostenSaetze(saetze(), BigDecimal.ZERO);

        // 13 + 15 + 2 + 1,0 + 0,5 + 0,06 = 31,56 %
        assertThat(s.agAnteilSv(bd("500.00"), Beschaeftigungsart.MINIJOB, bd("1.7")))
                .isEqualByComparingTo("157.80");
    }

    @Test
    void sozialversicherungsfreierGeschaeftsfuehrerKostetKeinenAgAnteil() {
        LohnnebenkostenSaetze s = new LohnnebenkostenSaetze(saetze(), BigDecimal.ZERO);

        assertThat(s.agAnteilSv(bd("5000.00"), Beschaeftigungsart.GF_SV_FREI, null)).isEqualByComparingTo("0");
    }

    @Test
    void keinBruttoKeinAgAnteilUndKeinBg() {
        LohnnebenkostenSaetze s = new LohnnebenkostenSaetze(saetze(), bd("1.5"));

        assertThat(s.agAnteilSv(null, Beschaeftigungsart.REGULAER, null)).isEqualByComparingTo("0");
        assertThat(s.agAnteilSv(bd("-1"), Beschaeftigungsart.REGULAER, null)).isEqualByComparingTo("0");
        assertThat(s.bgBeitrag(null)).isEqualByComparingTo("0");
        assertThat(s.bgBeitrag(BigDecimal.ZERO)).isEqualByComparingTo("0");
    }

    @Test
    void bgBeitragIstProzentVomBrutto() {
        LohnnebenkostenSaetze s = new LohnnebenkostenSaetze(saetze(), bd("1.5"));

        assertThat(s.bgBeitrag(bd("3200.00"))).isEqualByComparingTo("48.00");
    }

    @Test
    void ohneBgSatzKeinBgBeitrag() {
        LohnnebenkostenSaetze s = new LohnnebenkostenSaetze(saetze(), null);

        assertThat(s.bgBeitrag(bd("3200.00"))).isEqualByComparingTo("0");
    }

    @Test
    void bgSatzEigenerWertVorGewerkSonstNull() {
        Gewerk gewerk = new Gewerk();
        gewerk.setBgSatzProzent(bd("2.1"));
        Firmeninformation firma = new Firmeninformation();
        firma.setGewerk(gewerk);

        assertThat(LohnnebenkostenSaetze.bgSatz(firma)).isEqualByComparingTo("2.1");
        firma.setBgSatzOverride(bd("1.3"));
        assertThat(LohnnebenkostenSaetze.bgSatz(firma)).isEqualByComparingTo("1.3");
        assertThat(LohnnebenkostenSaetze.bgSatz(null)).isEqualByComparingTo("0");
        assertThat(LohnnebenkostenSaetze.bgSatz(new Firmeninformation())).isEqualByComparingTo("0");
    }

    @Test
    void leereSaetzeRechnenNull() {
        LohnnebenkostenSaetze s = new LohnnebenkostenSaetze(SvSaetze.leer(), BigDecimal.ZERO);

        assertThat(s.agAnteilSv(bd("1000.00"), Beschaeftigungsart.REGULAER, null)).isEqualByComparingTo("0");
    }
}
