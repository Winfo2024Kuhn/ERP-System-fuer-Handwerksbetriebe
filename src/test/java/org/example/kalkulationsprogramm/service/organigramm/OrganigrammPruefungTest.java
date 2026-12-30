package org.example.kalkulationsprogramm.service.organigramm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.service.organigramm.OrganigrammTestdaten.*;

import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.domain.OrganigrammAusrichtung;
import org.example.kalkulationsprogramm.domain.OrganigrammFormat;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Art;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Stil;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Punkt;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class OrganigrammPruefungTest {

    private static final OrganigrammKarte MAX_KARTE = mitarbeiter("k-1", MAX);
    private static final OrganigrammKarte FREIE_KARTE = frei("k-2", "Chef");

    private static void abgelehnt(OrganigrammInhalt inhalt, String... stichworte) {
        assertThatThrownBy(() -> OrganigrammPruefung.pruefe(inhalt)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessageContainingAll(stichworte);
    }

    private static OrganigrammInhalt kopf(OrganigrammFormat format, OrganigrammAusrichtung lage, String titel, Double pt) {
        return new OrganigrammInhalt(format, lage, titel, pt, List.of(), List.of());
    }

    @Test
    @DisplayName("Ein gültiges Blatt bleibt, wie es ist")
    void gueltig() {
        OrganigrammInhalt blatt = blatt(List.of(MAX_KARTE, FREIE_KARTE), List.of(linie("v-1", "k-1", "k-2")));
        assertThat(OrganigrammPruefung.pruefe(blatt)).isEqualTo(blatt);
    }

    @Test
    @DisplayName("Leere Texte werden zu null, Zahlen auf zwei Stellen gerundet, fehlende Schalter ergänzt, fremde IDs entfernt")
    void normalisiert() {
        OrganigrammKarte roh = new OrganigrammKarte("k-1", Art.MITARBEITER, MAX, WERKSTATT, null, "  ", " Chef ", 10.004,
                20.006, 52.0, 20.0, null, null);
        OrganigrammKarte sauber = OrganigrammPruefung.pruefe(blatt(roh)).karten().getFirst();
        assertThat(sauber).isEqualTo(new OrganigrammKarte("k-1", Art.MITARBEITER, MAX, null, null, null, "Chef", 10.0,
                20.01, 52.0, 20.0, false, Stil.SCHLICHT));
    }

    @Test
    void ohneTitelHeisstEsOrganigramm() {
        assertThat(OrganigrammPruefung.pruefe(kopf(OrganigrammFormat.A4, OrganigrammAusrichtung.HOCH, " ", 10d)).titel())
                .isEqualTo("Organigramm");
    }

    @Test
    void kopfUnvollstaendig() {
        abgelehnt(null, "Blatt");
        abgelehnt(kopf(null, OrganigrammAusrichtung.QUER, null, 10d), "Blattgröße");
        abgelehnt(kopf(OrganigrammFormat.A4, null, null, 10d), "quer");
        abgelehnt(kopf(OrganigrammFormat.A4, OrganigrammAusrichtung.QUER, "x".repeat(101), 10d), "100 Zeichen");
        abgelehnt(new OrganigrammInhalt(OrganigrammFormat.A4, OrganigrammAusrichtung.QUER, null, 10d, null, List.of()), "Karten");
        abgelehnt(new OrganigrammInhalt(OrganigrammFormat.A4, OrganigrammAusrichtung.QUER, null, 10d, List.of(), null), "Linien");
    }

    @ParameterizedTest
    @ValueSource(doubles = { 3.99, 60.01, Double.NaN, Double.POSITIVE_INFINITY, -10 })
    void schriftgroesse(double pt) {
        abgelehnt(kopf(OrganigrammFormat.A4, OrganigrammAusrichtung.QUER, null, pt), "Schrift");
    }

    @ParameterizedTest
    @CsvSource({ "NaN,60,52,20", "100,Infinity,52,20", "100,60,NaN,20", "100,60,52,-Infinity", "100,60,4.9,20",
            "100,60,400.1,20", "100,60,52,2.9", "0,0,52,200.1", "-0.5,60,52,20", "100,-1,52,20", "369,60,52,20",
            "100,278,52,20", "1e300,60,52,20" })
    void karteAusserhalb(double x, double y, double breite, double hoehe) {
        abgelehnt(blatt(bei(MAX_KARTE, x, y, breite, hoehe)), "Karte");
    }

    @Test
    void karteGenauAmRandIstErlaubt() {
        OrganigrammInhalt blatt = blatt(bei(MAX_KARTE, 368, 277, 52, 20));
        assertThat(OrganigrammPruefung.pruefe(blatt)).isEqualTo(blatt);
    }

    @Test
    void karteOhneMasse() {
        abgelehnt(blatt(new OrganigrammKarte("k-1", Art.FREI, null, null, null, "Chef", null, null, 1d, 52d, 20d, false,
                Stil.SCHLICHT)), "Karte");
        abgelehnt(blatt(Collections.singletonList(null), List.of()), "Karte");
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "k 1", "k<1>", "'; DROP TABLE x; --", "ä",
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa" })
    void kennungen(String id) {
        abgelehnt(blatt(mitarbeiter(id, MAX)), "Kennung");
        abgelehnt(blatt(List.of(MAX_KARTE, FREIE_KARTE), List.of(linie(id, "k-1", "k-2"))), "Kennung");
    }

    @Test
    void doppelteOderFehlendeKennungen() {
        abgelehnt(blatt(MAX_KARTE, frei("k-1", "Chef")), "doppelt");
        abgelehnt(blatt(mitarbeiter(null, MAX)), "Kennung");
        abgelehnt(blatt(List.of(MAX_KARTE, FREIE_KARTE), List.of(linie("v-1", "k-1", "k-2"), linie("v-1", "k-2", "k-1"))),
                "doppelt");
    }

    @Test
    @DisplayName("Jede Art braucht ihre Angabe")
    void pflichtangabenJeArt() {
        abgelehnt(blatt(karte("k-1", null, MAX, null, null, null, null)), "Art");
        abgelehnt(blatt(karte("k-1", Art.MITARBEITER, null, null, null, "Max", null)), "Mitarbeiter");
        abgelehnt(blatt(karte("k-1", Art.ABTEILUNG, null, null, null, "Büro", null)), "Abteilung");
        abgelehnt(blatt(karte("k-1", Art.POSITION, null, null, null, null, " ")), "Position");
        abgelehnt(blatt(karte("k-1", Art.FREI, null, null, null, " ", "Chef")), "Text");
        assertThat(OrganigrammPruefung.pruefe(blatt(karte("k-1", Art.POSITION, null, null, null, null, "Schweißer")))
                .karten()).hasSize(1);
    }

    @Test
    void langeTexte() {
        abgelehnt(blatt(frei("k-1", "x".repeat(101))), "100 Zeichen");
        abgelehnt(blatt(karte("k-1", Art.MITARBEITER, MAX, null, null, null, "x".repeat(10_001))), "100 Zeichen");
        assertThat(OrganigrammPruefung.pruefe(blatt(frei("k-1", "x".repeat(100)))).karten()).hasSize(1);
    }

    @Test
    void hoechstzahlen() {
        List<OrganigrammKarte> karten = IntStream.rangeClosed(0, 500).mapToObj(i -> frei("k-" + i, "Chef")).toList();
        abgelehnt(blatt(karten, List.of()), "500 Karten");
        assertThat(OrganigrammPruefung.pruefe(blatt(karten.subList(0, 500), List.of())).karten()).hasSize(500);
        List<OrganigrammVerbindung> linien = IntStream.rangeClosed(0, 1000)
                .mapToObj(i -> linie("v-" + i, "k-1", "k-2")).toList();
        abgelehnt(blatt(List.of(MAX_KARTE, FREIE_KARTE), linien), "1000 Linien");
    }

    @Test
    void linienBrauchenZweiVerschiedeneVorhandeneKarten() {
        List<OrganigrammKarte> karten = List.of(MAX_KARTE, FREIE_KARTE);
        abgelehnt(blatt(karten, List.of(linie("v-1", "k-1", "k-1"))), "sich selbst");
        abgelehnt(blatt(karten, List.of(linie("v-1", "k-1", "k-9"))), "nicht mehr gibt");
        abgelehnt(blatt(karten, List.of(linie("v-1", null, "k-2"))), "nicht mehr gibt");
        abgelehnt(blatt(karten, Collections.singletonList(null)), "Linie");
        abgelehnt(blatt(karten, List.of(new OrganigrammVerbindung("v-1", "k-1", "k-2", null, null, null, List.of()))), "Linie");
    }

    @Test
    void linienpunkte() {
        UnaryOperator<List<Punkt>> mit = p -> {
            abgelehnt(blatt(List.of(MAX_KARTE, FREIE_KARTE), List.of(linie("v-1", "k-1", "k-2", p))), "Linie");
            return p;
        };
        Punkt gut = new Punkt(10d, 10d);
        mit.apply(null);
        mit.apply(List.of(gut));
        mit.apply(Collections.nCopies(41, gut));
        mit.apply(List.of(gut, new Punkt(Double.NaN, 10d)));
        mit.apply(List.of(gut, new Punkt(null, 10d)));
        mit.apply(List.of(gut, new Punkt(10d, 1e9)));
        mit.apply(java.util.Arrays.asList(gut, null));
    }
}
