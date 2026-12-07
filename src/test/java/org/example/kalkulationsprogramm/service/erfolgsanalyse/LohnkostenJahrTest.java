package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.repository.LohnsummeJeMonat;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;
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
        return new LohnnebenkostenSaetze(sv, BgSatzHerkunft.eigenerSatz(new BigDecimal("1.5")));
    }

    private static LohnsummeJeMonat zeile(int monat, Beschaeftigungsart art, String brutto) {
        return new LohnsummeJeMonat(monat, art, null, new BigDecimal(brutto));
    }

    @Test
    void monatEnthaeltBruttoPlusAgAnteilPlusBg() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2026,
                List.of(zeile(3, Beschaeftigungsart.REGULAER, "3200.00")), saetze(), null);

        // 3200 + 10 % AG-SV (320) + 1,5 % BG (48)
        assertThat(jahr.betrag(3)).isEqualTo(3568.00, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void mehrereGruppenImSelbenMonatWerdenAddiert() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2026, List.of(
                zeile(3, Beschaeftigungsart.REGULAER, "3200.00"),
                zeile(3, Beschaeftigungsart.GF_SV_FREI, "1000.00")), saetze(), null);

        // 3568 + 1000 + 0 SV + 15 BG
        assertThat(jahr.betrag(3)).isEqualTo(4583.00, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void monatOhneAbrechnungKostetNull() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2026,
                List.of(zeile(3, Beschaeftigungsart.REGULAER, "3200.00")), saetze(), null);

        assertThat(jahr.betrag(4)).isZero();
    }

    @Test
    void leereZeilenUndUngueltigeMonateWerdenUebersprungen() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2026, java.util.Arrays.asList(null,
                new LohnsummeJeMonat(null, Beschaeftigungsart.REGULAER, null, BigDecimal.TEN),
                new LohnsummeJeMonat(13, Beschaeftigungsart.REGULAER, null, BigDecimal.TEN),
                new LohnsummeJeMonat(2, Beschaeftigungsart.REGULAER, null, null)), saetze(), null);

        assertThat(jahr.jeMonat()).isEmpty();
    }

    // ==================== Beitrag laut Bescheid (Vertrag Regel 4) ====================

    private static final org.assertj.core.data.Offset<Double> CENT = org.assertj.core.data.Offset.offset(0.001);

    /** Ohne SV und ohne Satz – so steht im Monat nur Brutto + BG-Anteil aus dem Bescheid. */
    private static LohnnebenkostenSaetze nurBescheid() {
        return new LohnnebenkostenSaetze(SvSaetze.leer(), BgSatzHerkunft.eigenerSatz(new BigDecimal("9")));
    }

    @Test
    void mitBescheidIstDieBgSummeGenauDerBeitragVerteiltNachBrutto() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2025, List.of(
                zeile(1, Beschaeftigungsart.REGULAER, "1000.00"),
                zeile(2, Beschaeftigungsart.REGULAER, "1000.00"),
                zeile(3, Beschaeftigungsart.REGULAER, "1000.00")), nurBescheid(), new BigDecimal("100.00"));

        // 100 € / 3 = 33,33 je Monat, der Rest-Cent geht in den letzten Monat mit Brutto
        assertThat(jahr.betrag(1)).isEqualTo(1033.33, CENT);
        assertThat(jahr.betrag(2)).isEqualTo(1033.33, CENT);
        assertThat(jahr.betrag(3)).isEqualTo(1033.34, CENT);
        BigDecimal summe = jahr.jeMonat().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(summe).isEqualByComparingTo("3100.00");
    }

    @Test
    void mitBescheidZaehltDasBruttoAllerGruppenDesMonats() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2025, List.of(
                zeile(5, Beschaeftigungsart.REGULAER, "3000.00"),
                zeile(5, Beschaeftigungsart.MINIJOB, "1000.00"),
                zeile(6, Beschaeftigungsart.REGULAER, "4000.00")), nurBescheid(), new BigDecimal("3786.00"));

        // Mai und Juni je die Hälfte des Bruttos → je 1.893 €
        assertThat(jahr.betrag(5)).isEqualTo(4000.00 + 1893.00, CENT);
        assertThat(jahr.betrag(6)).isEqualTo(4000.00 + 1893.00, CENT);
    }

    @Test
    void mitBescheidAberOhneBruttoEntfaelltDerBgAnteil() {
        LohnkostenJahr leer = LohnkostenJahr.aus(2025, List.of(), nurBescheid(), new BigDecimal("3786.00"));
        assertThat(leer.jeMonat()).isEmpty();

        LohnkostenJahr null_ = LohnkostenJahr.aus(2025, List.of(zeile(4, Beschaeftigungsart.REGULAER, "0.00")),
                nurBescheid(), new BigDecimal("3786.00"));
        assertThat(null_.betrag(4)).isZero();
    }

    @Test
    void restCentGehtInDenLetztenMonatMitBrutto() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2025, List.of(
                zeile(1, Beschaeftigungsart.REGULAER, "1.00"),
                zeile(2, Beschaeftigungsart.REGULAER, "2.00"),
                zeile(12, Beschaeftigungsart.REGULAER, "0.00")), nurBescheid(), new BigDecimal("0.10"));

        // 0,10 × 1/3 = 0,03; Februar bekommt den Rest 0,07; Dezember (ohne Brutto) nichts
        assertThat(jahr.betrag(1)).isEqualTo(1.03, CENT);
        assertThat(jahr.betrag(2)).isEqualTo(2.07, CENT);
        assertThat(jahr.betrag(12)).isZero();
    }

    @Test
    void ohneBescheidWieBisherSatzMalBrutto() {
        LohnkostenJahr jahr = LohnkostenJahr.aus(2025, List.of(zeile(1, Beschaeftigungsart.REGULAER, "1000.00")),
                nurBescheid(), null);

        assertThat(jahr.betrag(1)).isEqualTo(1090.00, CENT);
    }
}
