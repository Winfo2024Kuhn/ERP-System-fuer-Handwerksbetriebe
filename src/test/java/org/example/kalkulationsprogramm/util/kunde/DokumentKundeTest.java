package org.example.kalkulationsprogramm.util.kunde;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.junit.jupiter.api.Test;

/** Reihenfolge: Kunde des Dokuments, sonst des Projekts, sonst der Anfrage. */
class DokumentKundeTest {

    @Test
    void dokumentVorProjektVorAnfrage() {
        AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
        assertThat(DokumentKunde.von(dokument)).isNull();

        Kunde ausAnfrage = new Kunde();
        Anfrage anfrage = new Anfrage();
        anfrage.setKunde(ausAnfrage);
        dokument.setAnfrage(anfrage);
        Projekt projekt = new Projekt();
        dokument.setProjekt(projekt);
        assertThat(DokumentKunde.von(dokument)).isSameAs(ausAnfrage);

        Kunde ausProjekt = new Kunde();
        projekt.setKundenId(ausProjekt);
        assertThat(DokumentKunde.von(dokument)).isSameAs(ausProjekt);

        Kunde amDokument = new Kunde();
        dokument.setKunde(amDokument);
        assertThat(DokumentKunde.von(dokument)).isSameAs(amDokument);
    }
}
