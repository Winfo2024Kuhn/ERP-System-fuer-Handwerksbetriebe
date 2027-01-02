package org.example.kalkulationsprogramm.service.nachkalkulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.anteil;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.bestellterArtikel;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.handeintrag;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.lagerartikel;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.zeit;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Die eine Rechnung hinter Projektseite, Erfolgsanalyse und Kundenakte. */
class ProjektErgebnisRechnungTest {

    private static final BigDecimal NETTO = new BigDecimal("1000.00");

    @Test
    @DisplayName("Netto minus Stunden mal Satz minus Handeintrag, Lagerware und Lieferantenrechnung")
    void alleBestandteile() {
        Projekt projekt = new Projekt();
        projekt.setZeitbuchungen(List.of(zeit("5", "60.00"), zeit("1.25", "48.00")));
        projekt.setMaterialkosten(List.of(handeintrag("100.00"), handeintrag(null)));

        ProjektErgebnis ergebnis = ProjektErgebnisRechnung.berechne(projekt, NETTO,
                List.of(lagerartikel(4, "2.50")), List.of(anteil(1, 10, 50, "119.00", "200.00")),
                new BigDecimal("20.00"));

        assertThat(ergebnis).isEqualTo(new ProjektErgebnis(new BigDecimal("1000.00"), new BigDecimal("360.00"),
                new BigDecimal("210.00"), new BigDecimal("20.00"), new BigDecimal("410.00")));
    }

    @Test
    @DisplayName("Bestellte Ware zählt nicht: Sie kommt über die Lieferantenrechnung ins Projekt")
    void bestellteWareZaehltNicht() {
        ProjektErgebnis ergebnis = ProjektErgebnisRechnung.berechne(new Projekt(), NETTO,
                List.of(bestellterArtikel(4, "500.00"), lagerartikel(1, null)), List.of(), null);

        assertThat(ergebnis.material()).isEqualByComparingTo("0");
        assertThat(ergebnis.ergebnis()).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("Gerundet wird erst am Ende: 3 × 0,0183 € sind 0,05 €, nicht 0,06 €")
    void rundetErstAmEnde() {
        ProjektErgebnis ergebnis = ProjektErgebnisRechnung.berechne(new Projekt(), NETTO,
                List.of(lagerartikel(1, "0.0183"), lagerartikel(1, "0.0183"), lagerartikel(1, "0.0183")), null, null);

        assertThat(ergebnis.material()).isEqualTo(new BigDecimal("0.05"));
        assertThat(ergebnis.ergebnis()).isEqualTo(new BigDecimal("999.95"));
    }

    @Test
    @DisplayName("Ohne Preis, Stunden und Material ist alles 0, unvollständige Zeiten zählen nicht")
    void leereWerte() {
        Projekt projekt = new Projekt();
        projekt.setZeitbuchungen(null);
        projekt.setMaterialkosten(null);
        ProjektErgebnis nichts = new ProjektErgebnis(new BigDecimal("0.00"), new BigDecimal("0.00"),
                new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"));
        assertThat(ProjektErgebnisRechnung.berechne(projekt, null, null, null, null)).isEqualTo(nichts);

        Zeitbuchung laeuftNoch = zeit(null, "60.00");
        projekt.setZeitbuchungen(List.of(laeuftNoch, zeit("3", null), zeit("3", null)));
        projekt.getZeitbuchungen().get(2).setArbeitsgangStundensatz(
                new org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz());
        projekt.setMaterialkosten(List.of());
        assertThat(ProjektErgebnisRechnung.berechne(projekt, null, List.of(), List.of(), null)).isEqualTo(nichts);
    }
}
