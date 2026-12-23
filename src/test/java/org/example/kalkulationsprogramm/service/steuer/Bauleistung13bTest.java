package org.example.kalkulationsprogramm.service.steuer;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Was der Kunde für § 13b mitbringen muss (Issue #566). */
class Bauleistung13bTest {

    private static AusgangsGeschaeftsDokument fuer(KundenArt art, String ustIdNr) {
        Kunde kunde = new Kunde();
        kunde.setKundenart(art);
        kunde.setUstIdNr(ustIdNr);
        AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
        dokument.setKunde(kunde);
        return dokument;
    }

    @Test
    void firmaMitUstIdNrPasst_auchUeberDasProjekt() {
        assertThat(Bauleistung13b.kundenSperrgrund(fuer(KundenArt.FIRMA, "DE123456789"))).isNull();
        assertThat(Bauleistung13b.kundenSperrgrund(fuer(KundenArt.FIRMA, "de 123 456 789"))).isNull();

        AusgangsGeschaeftsDokument ueberProjekt = new AusgangsGeschaeftsDokument();
        ueberProjekt.setProjekt(new Projekt());
        ueberProjekt.getProjekt().setKundenId(fuer(KundenArt.FIRMA, "DE123456789").getKunde());
        assertThat(Bauleistung13b.kundenSperrgrund(ueberProjekt)).isNull();
    }

    @Test
    void ohneKunde() {
        assertThat(Bauleistung13b.kundenSperrgrund(new AusgangsGeschaeftsDokument()))
                .isEqualTo("Wähl zuerst einen Kunden aus.");
    }

    @ParameterizedTest
    @CsvSource({"PRIVAT", "OEFFENTLICH", ","})
    void keineFirma(KundenArt art) {
        assertThat(Bauleistung13b.kundenSperrgrund(fuer(art, "DE123456789")))
                .isEqualTo("Geht nur bei Kunden, die als Firma angelegt sind.");
    }

    @ParameterizedTest
    @CsvSource({",", "' '", "DE12", "12345", "'; DROP TABLE kunde; --"})
    void ohneGueltigeUstIdNr(String ustIdNr) {
        assertThat(Bauleistung13b.kundenSperrgrund(fuer(KundenArt.FIRMA, ustIdNr)))
                .isEqualTo("Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.");
    }
}
