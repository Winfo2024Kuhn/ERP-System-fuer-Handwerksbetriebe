package org.example.kalkulationsprogramm.service.baustellenblatt;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.junit.jupiter.api.Test;

/** Kopfangaben des Baustellenblatts aus Projekt bzw. Anfrage. Dummy-Daten: Max Mustermann. */
class BaustellenblattDatenTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 16);

    private static Kunde kunde() {
        Kunde kunde = new Kunde();
        kunde.setName("Max Mustermann");
        kunde.setKundennummer("K-1042");
        kunde.setStrasse("Kundenweg 9");
        kunde.setPlz("54321");
        kunde.setOrt("Kundenstadt");
        return kunde;
    }

    @Test
    void projektMitBaustellenAdresse() {
        Projekt projekt = new Projekt();
        projekt.setId(5L);
        projekt.setBauvorhaben("Geländer Treppenhaus");
        projekt.setAuftragsnummer("2026-118");
        projekt.setStrasse("Musterstraße 1");
        projekt.setPlz("12345");
        projekt.setOrt("Musterstadt");
        projekt.setKundenId(kunde());

        BaustellenblattDaten daten = BaustellenblattDaten.ausProjekt(projekt, HEUTE);

        assertThat(daten.projekt()).isEqualTo("Geländer Treppenhaus");
        assertThat(daten.nummerLabel()).isEqualTo("Auftragsnummer");
        assertThat(daten.nummer()).isEqualTo("2026-118");
        assertThat(daten.kunde()).isEqualTo("Max Mustermann");
        assertThat(daten.adresse()).isEqualTo("Musterstraße 1, 12345 Musterstadt");
        assertThat(daten.kundennummer()).isEqualTo("K-1042");
        assertThat(daten.druckdatum()).isEqualTo("16.12.2026");
    }

    @Test
    void ohneBaustellenAdresseGiltDieKundenadresse() {
        Projekt projekt = new Projekt();
        projekt.setStrasse("  ");
        projekt.setKundenId(kunde());

        assertThat(BaustellenblattDaten.ausProjekt(projekt, HEUTE).adresse())
                .isEqualTo("Kundenweg 9, 54321 Kundenstadt");
    }

    @Test
    void leereWerteWerdenZumStrich() {
        BaustellenblattDaten daten = BaustellenblattDaten.ausProjekt(new Projekt(), HEUTE);

        assertThat(daten.projekt()).isEqualTo("–");
        assertThat(daten.nummer()).isEqualTo("–");
        assertThat(daten.kunde()).isEqualTo("–");
        assertThat(daten.adresse()).isEqualTo("–");
        assertThat(daten.kundennummer()).isEqualTo("–");
    }

    @Test
    void teilAdresseOhneStrasse() {
        Projekt projekt = new Projekt();
        projekt.setOrt("Musterstadt");

        assertThat(BaustellenblattDaten.ausProjekt(projekt, HEUTE).adresse()).isEqualTo("Musterstadt");
    }

    @Test
    void anfrageZeigtNummerUndProjektAdresse() {
        Anfrage anfrage = new Anfrage();
        anfrage.setId(77L);
        anfrage.setBauvorhaben("Vordach Hauseingang");
        anfrage.setProjektStrasse("Musterstraße 1");
        anfrage.setProjektPlz("12345");
        anfrage.setProjektOrt("Musterstadt");
        anfrage.setKunde(kunde());

        BaustellenblattDaten daten = BaustellenblattDaten.ausAnfrage(anfrage, HEUTE);

        assertThat(daten.nummerLabel()).isEqualTo("Anfrage");
        assertThat(daten.nummer()).isEqualTo("Nr. 77");
        assertThat(daten.adresse()).isEqualTo("Musterstraße 1, 12345 Musterstadt");
        assertThat(daten.kunde()).isEqualTo("Max Mustermann");
    }

    @Test
    void anfrageOhneProjektAdresseNimmtKundenadresseUndOhneKundeStrich() {
        Anfrage mitKunde = new Anfrage();
        mitKunde.setId(1L);
        mitKunde.setKunde(kunde());
        assertThat(BaustellenblattDaten.ausAnfrage(mitKunde, HEUTE).adresse())
                .isEqualTo("Kundenweg 9, 54321 Kundenstadt");

        Anfrage ohneKunde = new Anfrage();
        ohneKunde.setId(2L);
        BaustellenblattDaten daten = BaustellenblattDaten.ausAnfrage(ohneKunde, HEUTE);
        assertThat(daten.kunde()).isEqualTo("–");
        assertThat(daten.kundennummer()).isEqualTo("–");
        assertThat(daten.adresse()).isEqualTo("–");
    }

    @Test
    void freitexteWerdenEinzeiligUndGekuerzt() {
        Projekt projekt = new Projekt();
        projekt.setBauvorhaben("Zeile eins\nZeile zwei " + "x".repeat(10_000));

        String projektText = BaustellenblattDaten.ausProjekt(projekt, HEUTE).projekt();

        assertThat(projektText).doesNotContain("\n").startsWith("Zeile eins Zeile zwei").endsWith("…");
        assertThat(projektText.length()).isLessThanOrEqualTo(BaustellenblattDaten.MAX_ZEICHEN);
    }
}
