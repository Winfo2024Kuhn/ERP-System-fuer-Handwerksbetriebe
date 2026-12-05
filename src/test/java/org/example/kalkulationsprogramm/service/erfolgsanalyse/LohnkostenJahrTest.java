package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.repository.LohnsummeJeMonat;
import org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetze;
import org.example.kalkulationsprogramm.service.lohn.SvSaetze;
import org.junit.jupiter.api.Test;

/** Tatsächliche Lohnkosten je Monat. */
class LohnkostenJahrTest {

    /** Nur RV gesamt 20 % → AG-Anteil 10 %; BG 1,5 %. */
    private static LohnnebenkostenSaetze saetze() {
        SvSaetze sv = new SvSaetze(BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO);
        return new LohnnebenkostenSaetze(sv, new BigDecimal("1.5"));
    }

    private static LohnsummeJeMonat zeile(int monat, Beschaeftigungsart art, String brutto) {
        return new LohnsummeJeMonat(monat, art, null, new BigDecimal(brutto));
    }

    @Test
    void monatEnthaeltBruttoPlusAgAnteilPlusBg() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2026,
                List.of(zeile(3, Beschaeftigungsart.REGULAER, "3200.00")), saetze());

        // 3200 + 10 % AG-SV (320) + 1,5 % BG (48)
        assertThat(jahr.betrag(3)).isEqualTo(3568.00, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void mehrereGruppenImSelbenMonatWerdenAddiert() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2026, List.of(
                zeile(3, Beschaeftigungsart.REGULAER, "3200.00"),
                zeile(3, Beschaeftigungsart.GF_SV_FREI, "1000.00")), saetze());

        // 3568 + 1000 + 0 SV + 15 BG
        assertThat(jahr.betrag(3)).isEqualTo(4583.00, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void monatOhneAbrechnungKostetNull() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2026,
                List.of(zeile(3, Beschaeftigungsart.REGULAER, "3200.00")), saetze());

        assertThat(jahr.betrag(4)).isZero();
    }

    @Test
    void leereZeilenUndUngueltigeMonateWerdenUebersprungen() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2026, java.util.Arrays.asList(null,
                new LohnsummeJeMonat(null, Beschaeftigungsart.REGULAER, null, BigDecimal.TEN),
                new LohnsummeJeMonat(13, Beschaeftigungsart.REGULAER, null, BigDecimal.TEN),
                new LohnsummeJeMonat(2, Beschaeftigungsart.REGULAER, null, null)), saetze());

        assertThat(jahr.jeMonat()).isEmpty();
    }
}
