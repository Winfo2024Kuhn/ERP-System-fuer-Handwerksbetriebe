package org.example.kalkulationsprogramm.service.dokumentstand;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Feste Fingerabdrücke aus der Zeit vor dem Leistungsdatum: Sie stehen so in der Datenbank. Ändert
 * sich die Formel, gälte jeder alte Stand plötzlich als geändert und bekäme beim nächsten Export
 * grundlos einen neuen Stand.
 */
class DokumentStandFingerabdruckTest {

    private static AusgangsGeschaeftsDokument dokument() {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setBetreff("Geländer Musterstraße");
        d.setBetragNetto(new BigDecimal("240.00"));
        d.setMwstSatz(new BigDecimal("0.1900"));
        d.setZahlungszielTage(14);
        d.setRechnungsadresseOverride("Max Mustermann\nMusterweg 1");
        d.setPositionenJson("{\"blocks\": [{\"id\":\"a\",\"type\":\"SERVICE\",\"quantity\":2,\"price\":120}]}");
        return d;
    }

    private static String abdruck(AusgangsGeschaeftsDokument d) {
        return DokumentStandInhalt.von(d).fingerabdruck();
    }

    @Test
    @DisplayName("Ohne Leistungsdatum bleibt der Fingerabdruck alter Stände gleich")
    void alteFingerabdrueckeBleibenGueltig() {
        AusgangsGeschaeftsDokument d = dokument();
        assertThat(abdruck(d)).isEqualTo("8bde5289d8aea0e83a32b16bade0a34f7b7c6311af1d91e776799774a355eaff");
        d.setSteuerart(Steuerart.KLEINUNTERNEHMER);
        assertThat(abdruck(d)).isEqualTo("72e9e350981d5da9bb5fb801881abab0370e8dd043c21f2f13504210513443bf");
    }

    @Test
    @DisplayName("Eingetragenes Leistungsdatum zählt mit: Tag, Zeitraum und nichts sind drei verschiedene Inhalte")
    void leistungsdatumZaehltMit() {
        AusgangsGeschaeftsDokument d = dokument();
        String ohne = abdruck(d);
        d.setLeistungsdatum(LocalDate.of(2026, 12, 1));
        String tag = abdruck(d);
        d.setLeistungsdatumBis(LocalDate.of(2026, 12, 15));
        assertThat(Set.of(ohne, tag, abdruck(d))).hasSize(3);
    }
}
