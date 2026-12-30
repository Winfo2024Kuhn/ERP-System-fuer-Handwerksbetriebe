package org.example.kalkulationsprogramm.service.organigramm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.organigramm.OrganigrammTestdaten.*;

import java.util.List;

import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBekannt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Art;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OrganigrammAenderungenTest {

    private static final OrganigrammAenderungen KEINE = new OrganigrammAenderungen(List.of(), List.of(), List.of(), List.of());

    private static OrganigrammAenderungen seit(OrganigrammInhalt blatt, OrganigrammStammdaten beimSpeichern,
            OrganigrammStammdaten heute) {
        OrganigrammMerker merker = OrganigrammMerker.aus(blatt, beimSpeichern, leer(), leer(),
                new OrganigrammBekannt(beimSpeichern.aktive().stream().map(OrganigrammStammdaten.Person::id).toList(),
                        List.copyOf(beimSpeichern.abteilungen().keySet())));
        return OrganigrammAenderungen.seit(merker, OrganigrammAufloesung.loese(blatt, heute, merker), heute);
    }

    @Test
    void direktNachDemSpeichernNichts() {
        OrganigrammAenderungen a = seit(blatt(mitarbeiter("k-1", MAX)), betrieb(), betrieb());
        assertThat(a).isEqualTo(KEINE);
    }

    @Test
    @DisplayName("Neue Mitarbeiter und Abteilungen, alphabetisch")
    void neue() {
        OrganigrammStammdaten vorher = new OrganigrammStammdaten(List.of(), List.of(), List.of());
        OrganigrammAenderungen a = seit(blatt(), vorher, betrieb());
        assertThat(a.neueMitarbeiter()).extracting(IdName::name).containsExactly("Erika Musterfrau", "Max Mustermann");
        assertThat(a.neueAbteilungen()).extracting(IdName::name).containsExactly("Werkstatt");
    }

    @Test
    @DisplayName("Wer wieder aktiv ist und schon auf dem Blatt steht, ist nicht neu")
    void rueckkehrer() {
        OrganigrammAenderungen a = seit(blatt(mitarbeiter("k-1", MAX)), betrieb(max(false), erika()), betrieb());
        assertThat(a).isEqualTo(KEINE);
    }

    @Test
    @DisplayName("Ausgeschieden zählt nur, wer auf dem Blatt steht und beim Speichern noch aktiv war")
    void unbesetzt() {
        OrganigrammStammdaten ohneMax = betrieb(max(false), erika());
        OrganigrammInhalt mitMax = blatt(mitarbeiter("k-1", MAX));
        OrganigrammAenderungen a = seit(mitMax, betrieb(), ohneMax);
        assertThat(a.unbesetzt()).singleElement().satisfies(u -> {
            assertThat(u.mitarbeiterId()).isEqualTo(MAX);
            assertThat(u.rolle()).isEqualTo("Werkstattleiter");
            assertThat(u.seit()).isNotNull();
        });
        assertThat(a.anzahlAusgeschieden()).isEqualTo(1);
        assertThat(seit(mitMax, ohneMax, ohneMax)).isEqualTo(KEINE);
        assertThat(seit(blatt(mitarbeiter("k-1", ERIKA)), betrieb(), ohneMax)).isEqualTo(KEINE);
    }

    @Test
    @DisplayName("Eine Person auf mehreren Karten: eine Meldung je Rolle, gezählt wird die Person einmal")
    void mehrfach() {
        OrganigrammInhalt blatt = blatt(mitarbeiter("k-1", MAX), mitarbeiter("k-2", MAX),
                karte("k-3", Art.MITARBEITER, MAX, null, null, null, "Ersthelfer"));
        OrganigrammAenderungen a = seit(blatt, betrieb(), betrieb(max(false)));
        assertThat(a.unbesetzt()).extracting(OrganigrammAenderungen.Unbesetzt::rolle)
                .containsExactly("Werkstattleiter", "Ersthelfer");
        assertThat(a.anzahlAusgeschieden()).isEqualTo(1);
    }

    @Test
    void geloeschteAbteilung() {
        OrganigrammStammdaten ohne = new OrganigrammStammdaten(List.of(max(true), erika()), List.of(), List.of());
        OrganigrammInhalt blatt = blatt(abteilung("k-1", WERKSTATT));
        assertThat(seit(blatt, betrieb(), ohne).entfalleneAbteilungen())
                .containsExactly(new IdName(WERKSTATT, "Werkstatt"));
        assertThat(seit(blatt(), betrieb(), ohne)).isEqualTo(KEINE);
    }
}
