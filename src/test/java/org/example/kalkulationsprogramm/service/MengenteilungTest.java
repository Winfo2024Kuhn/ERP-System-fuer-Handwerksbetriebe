package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Eingabe;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Teil;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Ziel;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.ZielBetrag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Eine Position geht nach Menge an mehrere Projekte: Der Beleg muss immer auf den Cent aufgehen. */
class MengenteilungTest {

    private static final Ziel A = new Ziel(1L, null);
    private static final Ziel B = new Ziel(2L, null);
    private static final Ziel C = new Ziel(3L, null);
    private static final Ziel LAGER = new Ziel(null, 9L);

    private static Eingabe geteilt(long id, String betrag, Teil... teile) {
        return new Eingabe(id, PositionsArt.WARE, new BigDecimal(betrag), List.of(teile), Set.of());
    }

    private static Teil teil(Ziel ziel, String menge) {
        return new Teil(ziel, new BigDecimal(menge));
    }

    private static Eingabe zeile(PositionsArt art, String betrag, Long... bezug) {
        return new Eingabe(99L, art, new BigDecimal(betrag), List.of(), Set.of(bezug));
    }

    private static BigDecimal summe(List<ZielBetrag> ziele, java.util.function.Function<ZielBetrag, BigDecimal> wert) {
        return ziele.stream().map(wert).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    @DisplayName("10 Stk zu 100 €: 6 für A, 4 für B")
    void teiltDenPreisNachMenge() {
        var ergebnis = PositionsAufteilung.berechne(List.of(geteilt(1, "100", teil(A, "6"), teil(B, "4"))),
                new BigDecimal("100.00"), new BigDecimal("119.00"));

        assertThat(ergebnis.nichtZugeordnet()).isZero();
        assertThat(ergebnis.ziele()).extracting(ZielBetrag::ziel).containsExactly(A, B);
        assertThat(ergebnis.ziele().get(0).betragNetto()).isEqualByComparingTo("60.00");
        assertThat(ergebnis.ziele().get(1).betragBrutto()).isEqualByComparingTo("47.60");
    }

    @Test
    @DisplayName("Drittel mit Fracht, Rabatt und Kostenstelle ergeben genau den Belegbetrag")
    void drittelGehenAufDenCentAuf() {
        var ergebnis = PositionsAufteilung.berechne(List.of(
                        geteilt(1, "100.01", teil(A, "1"), teil(B, "1"), teil(C, "1")),
                        geteilt(2, "33.34", teil(LAGER, "0.333"), teil(A, "0.667")),
                        zeile(PositionsArt.NEBENKOSTEN, "17.77", 1L), zeile(PositionsArt.RABATT, "-3.33")),
                new BigDecimal("147.79"), new BigDecimal("175.87"));

        assertThat(summe(ergebnis.ziele(), ZielBetrag::betragNetto)).isEqualByComparingTo("147.79");
        assertThat(summe(ergebnis.ziele(), ZielBetrag::betragBrutto)).isEqualByComparingTo("175.87");
        assertThat(summe(ergebnis.ziele(), ZielBetrag::warenwert)).isEqualByComparingTo(ergebnis.warenwert());
        assertThat(ergebnis.ziele()).allSatisfy(z -> assertThat(z.warenwert().scale()).isLessThanOrEqualTo(2));
    }

    @Test
    @DisplayName("Ein Zuschlag zu einer geteilten Position folgt ihren Teilmengen")
    void zuschlagFolgtDenTeilmengen() {
        var ergebnis = PositionsAufteilung.berechne(List.of(geteilt(1, "80", teil(A, "3"), teil(B, "1")),
                        geteilt(2, "20", teil(B, "5")), zeile(PositionsArt.NEBENKOSTEN, "40", 1L)),
                new BigDecimal("140.00"), null);

        // A: 60 + 30, B: 20 + 20 + 10
        assertThat(ergebnis.ziele().get(0).betragNetto()).isEqualByComparingTo("90.00");
        assertThat(ergebnis.ziele().get(1).betragNetto()).isEqualByComparingTo("50.00");
        assertThat(ergebnis.nebenkostenMitBezug()).isEqualByComparingTo("40");
    }

    @Test
    @DisplayName("Viele krumme Teilungen: Die Summe stimmt immer")
    void summeStimmtImmer() {
        for (int cent = 1; cent < 200; cent += 7) {
            BigDecimal betrag = new BigDecimal(cent).movePointLeft(2).add(new BigDecimal("9.99"));
            var ergebnis = PositionsAufteilung.berechne(
                    Arrays.asList(geteilt(1, betrag.toPlainString(), teil(A, "0.001"), teil(B, "2.777"), teil(C, "7"))),
                    betrag, betrag.multiply(new BigDecimal("1.19")).setScale(2, java.math.RoundingMode.HALF_UP));
            assertThat(summe(ergebnis.ziele(), ZielBetrag::betragNetto)).isEqualByComparingTo(betrag);
        }
    }
}
