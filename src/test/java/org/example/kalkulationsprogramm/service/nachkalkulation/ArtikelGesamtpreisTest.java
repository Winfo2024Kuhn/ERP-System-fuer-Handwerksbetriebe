package org.example.kalkulationsprogramm.service.nachkalkulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.artikel;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.bestellterArtikel;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.lagerartikel;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.preisstand;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.ArtikelInProjekt;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Was eine Artikelposition insgesamt kostet – dieselbe Regel für Anzeige und Nachkalkulation. */
class ArtikelGesamtpreisTest {

    @Test
    @DisplayName("Lagerware: Preis je Einheit mal Menge, der verknüpfte Preisstand geht vor")
    void lagerware() {
        ArtikelInProjekt artikel = lagerartikel(4, "2.50");
        assertThat(ArtikelGesamtpreis.fuer(artikel)).isEqualByComparingTo("10.00");

        artikel.setLieferantenArtikelPreis(preisstand("3.00"));
        assertThat(ArtikelGesamtpreis.fuer(artikel)).isEqualByComparingTo("12.00");
    }

    @Test
    @DisplayName("Preisstand ohne Preis: Es zählt der beim Anlegen festgehaltene Einzelpreis")
    void preisstandOhnePreis() {
        ArtikelInProjekt artikel = lagerartikel(4, "2.50");
        artikel.setLieferantenArtikelPreis(preisstand(null));
        assertThat(ArtikelGesamtpreis.fuer(artikel)).isEqualByComparingTo("10.00");
    }

    @Test
    @DisplayName("Abgehakte Bestellung: Die gespeicherte Summe gilt, ohne noch einmal mal Menge zu rechnen")
    void abgehakteBestellung() {
        ArtikelInProjekt artikel = bestellterArtikel(4, "50.00");
        artikel.setLieferantenArtikelPreis(preisstand("3.00"));
        assertThat(ArtikelGesamtpreis.fuer(artikel)).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("Menge je Verrechnungseinheit; fehlt sie oder die Einheit, ist sie 0")
    void menge() {
        ArtikelInProjekt meter = artikel(Verrechnungseinheit.LAUFENDE_METER, "1.00");
        assertThat(ArtikelGesamtpreis.menge(meter)).isEqualByComparingTo("0");
        meter.setMeter(new BigDecimal("6.50"));
        assertThat(ArtikelGesamtpreis.menge(meter)).isEqualByComparingTo("6.50");

        ArtikelInProjekt flaeche = artikel(Verrechnungseinheit.QUADRATMETER, "1.00");
        flaeche.setMeter(new BigDecimal("2.25"));
        assertThat(ArtikelGesamtpreis.menge(flaeche)).isEqualByComparingTo("2.25");

        ArtikelInProjekt kilo = artikel(Verrechnungseinheit.KILOGRAMM, "1.00");
        assertThat(ArtikelGesamtpreis.menge(kilo)).isEqualByComparingTo("0");
        kilo.setKilogramm(new BigDecimal("12.30"));
        assertThat(ArtikelGesamtpreis.menge(kilo)).isEqualByComparingTo("12.30");

        assertThat(ArtikelGesamtpreis.menge(artikel(Verrechnungseinheit.STUECK, "1.00"))).isEqualByComparingTo("0");
        assertThat(ArtikelGesamtpreis.menge(artikel(null, "1.00"))).isEqualByComparingTo("0");
        assertThat(ArtikelGesamtpreis.menge(new ArtikelInProjekt())).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Ohne jeden Preis gibt es keinen Gesamtpreis")
    void ohnePreis() {
        assertThat(ArtikelGesamtpreis.fuer(lagerartikel(4, null))).isNull();
    }
}
