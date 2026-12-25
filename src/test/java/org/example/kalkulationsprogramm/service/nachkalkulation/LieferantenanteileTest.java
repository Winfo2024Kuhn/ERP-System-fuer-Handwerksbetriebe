package org.example.kalkulationsprogramm.service.nachkalkulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.anteil;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Betrag, mit dem ein zugeordnetes Lieferantendokument im Projekt steht. */
class LieferantenanteileTest {

    @Test
    @DisplayName("Netto mal Prozent geht vor; der gespeicherte Betrag (Altdaten brutto) zählt dann nicht")
    void nettoMalProzent() {
        assertThat(Lieferantenanteile.betrag(new BigDecimal("100.00"), 75, new BigDecimal("89.25")))
                .isEqualTo(new BigDecimal("75.00"));
        // 33 % von 10,05 = 3,3165 → auf den Cent kaufmännisch gerundet
        assertThat(Lieferantenanteile.betrag(new BigDecimal("10.05"), 33, null)).isEqualTo(new BigDecimal("3.32"));
    }

    @Test
    @DisplayName("Ohne Netto oder ohne Prozent gilt der gespeicherte Betrag")
    void rueckfall() {
        assertThat(Lieferantenanteile.betrag(null, 50, new BigDecimal("59.50"))).isEqualByComparingTo("59.50");
        assertThat(Lieferantenanteile.betrag(new BigDecimal("100.00"), null, new BigDecimal("40.00")))
                .isEqualByComparingTo("40.00");
        assertThat(Lieferantenanteile.betrag(null, null, null)).isNull();
    }

    @Test
    @DisplayName("Je Dokument zählt eine Zuordnung – die letzte, wie in der Liste am Projekt")
    void jeDokumentEinmal() {
        assertThat(Lieferantenanteile.summe(List.of(
                anteil(1, 10, 50, null, "200.00"),
                anteil(1, 11, null, "30.00", null),
                anteil(1, 10, 25, null, "200.00")))).isEqualByComparingTo("80.00");
    }

    @Test
    @DisplayName("Leere Liste und fehlende Beträge ergeben 0")
    void leer() {
        assertThat(Lieferantenanteile.summe(List.of())).isEqualByComparingTo("0");
        assertThat(Lieferantenanteile.summe(null)).isEqualByComparingTo("0");
        assertThat(Lieferantenanteile.summe(List.of(anteil(1, 10, null, null, null)))).isEqualByComparingTo("0");
    }
}
