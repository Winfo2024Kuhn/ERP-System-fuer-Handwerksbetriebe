package org.example.kalkulationsprogramm.service.bgbescheid;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Gewerk;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzQuelle;
import org.example.kalkulationsprogramm.repository.BgBescheidWerte;
import org.junit.jupiter.api.Test;

/** Regel 3 des Vertrags: welcher BG-Satz für ein Jahr gilt. */
class BgSatzRegelTest {

    private static BigDecimal bd(String wert) {
        return new BigDecimal(wert);
    }

    private static BgBescheidWerte bescheid(int jahr, String beitrag, String lohnsumme) {
        return new BgBescheidWerte(jahr, bd(beitrag), bd(lohnsumme));
    }

    private static Firmeninformation firma(String eigenerSatz, String gewerkSatz) {
        Firmeninformation firma = new Firmeninformation();
        if (eigenerSatz != null) {
            firma.setBgSatzOverride(bd(eigenerSatz));
        }
        if (gewerkSatz != null) {
            Gewerk gewerk = new Gewerk();
            gewerk.setName("Metallbau");
            gewerk.setBgSatzProzent(bd(gewerkSatz));
            firma.setGewerk(gewerk);
        }
        return firma;
    }

    @Test
    void satzEinesBescheidsIstBeitragDurchLohnsummeMitVierStellen() {
        assertThat(BgSatzRegel.satz(bd("3786.00"), bd("176900.00"))).isEqualByComparingTo("2.1402");
        assertThat(BgSatzRegel.satz(bd("3786.00"), bd("176900.00")).scale()).isEqualTo(4);
        assertThat(BgSatzRegel.satz(bd("1"), bd("3"))).isEqualByComparingTo("33.3333");
        assertThat(BgSatzRegel.satz(bd("2"), bd("3"))).isEqualByComparingTo("66.6667");
    }

    @Test
    void bescheidDesJahresGehtVor() {
        BgSatzRegel regel = BgSatzRegel.aus(List.of(bescheid(2024, "1000", "100000"),
                bescheid(2025, "3786.00", "176900.00")), firma("3.5", "1.85"));

        BgSatzHerkunft satz = regel.fuerJahr(2025);

        assertThat(satz.prozent()).isEqualByComparingTo("2.1402");
        assertThat(satz.quelle()).isEqualTo(BgSatzQuelle.BESCHEID);
        assertThat(satz.bescheidJahr()).isEqualTo(2025);
        assertThat(satz.gewerkName()).isNull();
    }

    @Test
    void ohneBescheidDesJahresGiltDerNeuesteFruehere() {
        BgSatzRegel regel = BgSatzRegel.aus(List.of(bescheid(2023, "900", "100000"),
                bescheid(2025, "3786.00", "176900.00"), bescheid(2024, "1000", "100000")), firma(null, "1.85"));

        BgSatzHerkunft satz = regel.fuerJahr(2026);

        assertThat(satz.bescheidJahr()).isEqualTo(2025);
        assertThat(satz.prozent()).isEqualByComparingTo("2.1402");
        assertThat(regel.fuerJahr(2030).bescheidJahr()).isEqualTo(2025);
    }

    @Test
    void ohneFruehereGiltDerAeltesteSpaetere() {
        BgSatzRegel regel = BgSatzRegel.aus(List.of(bescheid(2026, "2000", "100000"),
                bescheid(2025, "1000", "100000")), firma("3.5", null));

        BgSatzHerkunft satz = regel.fuerJahr(2020);

        assertThat(satz.bescheidJahr()).isEqualTo(2025);
        assertThat(satz.prozent()).isEqualByComparingTo("1.0000");
    }

    @Test
    void ohneBescheidEigenerSatzVorGewerkSonstKeiner() {
        BgSatzHerkunft eigener = BgSatzRegel.aus(List.of(), firma("3.5", "1.85")).fuerJahr(2026);
        assertThat(eigener.quelle()).isEqualTo(BgSatzQuelle.EIGENER_SATZ);
        assertThat(eigener.prozent()).isEqualByComparingTo("3.5");
        assertThat(eigener.bescheidJahr()).isNull();
        assertThat(eigener.gewerkName()).isNull();

        BgSatzHerkunft gewerk = BgSatzRegel.aus(List.of(), firma(null, "1.85")).fuerJahr(2026);
        assertThat(gewerk.quelle()).isEqualTo(BgSatzQuelle.GEWERK);
        assertThat(gewerk.prozent()).isEqualByComparingTo("1.85");
        assertThat(gewerk.gewerkName()).isEqualTo("Metallbau");

        BgSatzHerkunft keiner = BgSatzRegel.aus(List.of(), firma(null, null)).fuerJahr(2026);
        assertThat(keiner.quelle()).isEqualTo(BgSatzQuelle.KEINER);
        assertThat(keiner.prozent()).isEqualByComparingTo("0");

        assertThat(BgSatzRegel.aus(List.of(), null).fuerJahr(2026).quelle()).isEqualTo(BgSatzQuelle.KEINER);
    }

    @Test
    void gewerkOhneSatzZaehltAlsKeiner() {
        Firmeninformation firma = firma(null, "1.85");
        firma.getGewerk().setBgSatzProzent(null);

        assertThat(BgSatzRegel.aus(List.of(), firma).fuerJahr(2026).quelle()).isEqualTo(BgSatzQuelle.KEINER);
    }

    @Test
    void ohneEigenenBescheidLaesstDenBescheidDesJahresWeg() {
        BgSatzRegel regel = BgSatzRegel.aus(List.of(bescheid(2024, "1850", "100000"),
                bescheid(2025, "3786.00", "176900.00")), firma(null, "1.85"));

        assertThat(regel.ohneEigenenBescheid(2025).bescheidJahr()).isEqualTo(2024);
        assertThat(regel.ohneEigenenBescheid(2025).prozent()).isEqualByComparingTo("1.85");
        assertThat(regel.ohneEigenenBescheid(2024).bescheidJahr()).isEqualTo(2025);
        assertThat(BgSatzRegel.aus(List.of(bescheid(2025, "1", "100")), firma(null, "1.85"))
                .ohneEigenenBescheid(2025).quelle()).isEqualTo(BgSatzQuelle.GEWERK);
    }

    @Test
    void unbrauchbareBescheideWerdenUebersprungen() {
        BgSatzRegel regel = BgSatzRegel.aus(java.util.Arrays.asList(null,
                new BgBescheidWerte(2025, null, bd("100")), new BgBescheidWerte(2024, bd("1"), BigDecimal.ZERO)),
                firma(null, "1.85"));

        assertThat(regel.fuerJahr(2025).quelle()).isEqualTo(BgSatzQuelle.GEWERK);
    }

    @Test
    void beitragLautBescheidNurFuerDasJahrDesBescheids() {
        BgSatzRegel regel = BgSatzRegel.aus(List.of(bescheid(2025, "3786.00", "176900.00"),
                new BgBescheidWerte(2024, bd("500.00"), BigDecimal.ZERO)), firma(null, "1.85"));

        assertThat(regel.beitragLautBescheid(2025)).isEqualByComparingTo("3786.00");
        assertThat(regel.beitragLautBescheid(2026)).isNull();
        assertThat(regel.beitragLautBescheid(2024)).isNull();
    }
}
