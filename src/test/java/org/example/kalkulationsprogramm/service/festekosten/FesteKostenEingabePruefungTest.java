package org.example.kalkulationsprogramm.service.festekosten;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.FesteKostenRhythmus;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenEingabe;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;

/** Prüfung der Eingabe „feste Kosten“ mit den Meldungen aus dem Vertrag. */
class FesteKostenEingabePruefungTest {

    private static FesteKostenEingabe eingabe(String bezeichnung, String betrag, String rhythmus, String gruppe,
            String ab, String bis, String konto) {
        return new FesteKostenEingabe(bezeichnung, betrag == null ? null : new BigDecimal(betrag), rhythmus, gruppe,
                ab, bis, konto, null);
    }

    private static FesteKostenEingabe gueltig() {
        return eingabe("  Miete Werkstatt  ", "850", "MONATLICH", "RAUM", "2026-01", null, "4210");
    }

    private static void meldung(FesteKostenEingabe e, String text) {
        assertThatThrownBy(() -> FesteKostenEingabePruefung.pruefe(e))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage(text);
    }

    @Test
    void gueltigeEingabeWirdGetrimmtUndUmgewandelt() {
        var g = FesteKostenEingabePruefung.pruefe(gueltig());
        assertThat(g.bezeichnung()).isEqualTo("Miete Werkstatt");
        assertThat(g.betrag()).isEqualByComparingTo("850.00");
        assertThat(g.betrag().scale()).isEqualTo(2);
        assertThat(g.rhythmus()).isEqualTo(FesteKostenRhythmus.MONATLICH);
        assertThat(g.kostengruppe()).isEqualTo(BwaKostengruppe.RAUM);
        assertThat(g.abMonat()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(g.bisMonat()).isNull();
        assertThat(g.bwaKontonummer()).isEqualTo("4210");
    }

    @Test
    void endeWirdErsterDesMonats() {
        var g = FesteKostenEingabePruefung.pruefe(eingabe("Kfz-Steuer", "240", "JAEHRLICH", "FAHRZEUG", "2026-01",
                "2026-12", null));
        assertThat(g.bisMonat()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    void bezeichnungPflicht() {
        meldung(eingabe(null, "1", "MONATLICH", "RAUM", "2026-01", null, null), "Bitte geben Sie an, wofür die Kosten sind.");
        meldung(eingabe("   ", "1", "MONATLICH", "RAUM", "2026-01", null, null), "Bitte geben Sie an, wofür die Kosten sind.");
    }

    @Test
    void htmlInDerBezeichnungWirdEntfernt() {
        var g = FesteKostenEingabePruefung.pruefe(eingabe("<script>alert(1)</script>Miete", "1", "MONATLICH", "RAUM",
                "2026-01", null, null));
        assertThat(g.bezeichnung()).doesNotContain("<").doesNotContain(">").contains("Miete");
        meldung(eingabe("<b></b>", "1", "MONATLICH", "RAUM", "2026-01", null, null),
                "Bitte geben Sie an, wofür die Kosten sind.");
    }

    @Test
    void sqlTextBleibtNurText() {
        var g = FesteKostenEingabePruefung.pruefe(eingabe("'; DROP TABLE feste_kosten; --", "1", "MONATLICH", "RAUM",
                "2026-01", null, null));
        assertThat(g.bezeichnung()).isEqualTo("'; DROP TABLE feste_kosten; --");
    }

    @Test
    void bezeichnungHoechstens120Zeichen() {
        FesteKostenEingabePruefung.pruefe(eingabe("x".repeat(120), "1", "MONATLICH", "RAUM", "2026-01", null, null));
        meldung(eingabe("x".repeat(121), "1", "MONATLICH", "RAUM", "2026-01", null, null),
                "Die Bezeichnung darf höchstens 120 Zeichen lang sein.");
        meldung(eingabe("x".repeat(10_001), "1", "MONATLICH", "RAUM", "2026-01", null, null),
                "Die Bezeichnung darf höchstens 120 Zeichen lang sein.");
    }

    @Test
    void betragGroesserNull() {
        meldung(eingabe("Miete", null, "MONATLICH", "RAUM", "2026-01", null, null), "Der Betrag muss größer als 0 sein.");
        meldung(eingabe("Miete", "0", "MONATLICH", "RAUM", "2026-01", null, null), "Der Betrag muss größer als 0 sein.");
        meldung(eingabe("Miete", "-5", "MONATLICH", "RAUM", "2026-01", null, null), "Der Betrag muss größer als 0 sein.");
        meldung(eingabe("Miete", "0.001", "MONATLICH", "RAUM", "2026-01", null, null), "Der Betrag muss größer als 0 sein.");
    }

    @Test
    void betragHoechstens() {
        FesteKostenEingabePruefung.pruefe(eingabe("Miete", "9999999.99", "MONATLICH", "RAUM", "2026-01", null, null));
        meldung(eingabe("Miete", "10000000", "MONATLICH", "RAUM", "2026-01", null, null),
                "Der Betrag darf höchstens 9.999.999,99 € sein.");
    }

    @Test
    void rhythmusPflichtUndBekannt() {
        meldung(eingabe("Miete", "1", null, "RAUM", "2026-01", null, null), "Bitte wählen Sie, wie oft die Kosten anfallen.");
        meldung(eingabe("Miete", "1", "TAEGLICH", "RAUM", "2026-01", null, null), "Bitte wählen Sie, wie oft die Kosten anfallen.");
    }

    @Test
    void kostengruppePflichtUndBekannt() {
        meldung(eingabe("Miete", "1", "MONATLICH", null, "2026-01", null, null), "Bitte wählen Sie eine Kostengruppe.");
        meldung(eingabe("Miete", "1", "MONATLICH", "LOHN", "2026-01", null, null), "Bitte wählen Sie eine Kostengruppe.");
    }

    @Test
    void beginnPflichtUndAlsMonat() {
        String text = "Bitte geben Sie an, ab welchem Monat die Kosten anfallen.";
        meldung(eingabe("Miete", "1", "MONATLICH", "RAUM", null, null, null), text);
        meldung(eingabe("Miete", "1", "MONATLICH", "RAUM", "2026-13", null, null), text);
        meldung(eingabe("Miete", "1", "MONATLICH", "RAUM", "01.2026", null, null), text);
        meldung(eingabe("Miete", "1", "MONATLICH", "RAUM", "1899-01", null, null), text);
    }

    @Test
    void endeAlsMonatUndNichtVorDemBeginn() {
        meldung(eingabe("Miete", "1", "MONATLICH", "RAUM", "2026-05", "2026-xx", null),
                "Bitte geben Sie das Ende als Monat an.");
        meldung(eingabe("Miete", "1", "MONATLICH", "RAUM", "2026-05", "2026-04", null),
                "Das Ende darf nicht vor dem Beginn liegen.");
        var g = FesteKostenEingabePruefung.pruefe(eingabe("Miete", "1", "MONATLICH", "RAUM", "2026-05", "2026-05", null));
        assertThat(g.bisMonat()).isEqualTo(LocalDate.of(2026, 5, 1));
        var leer = FesteKostenEingabePruefung.pruefe(eingabe("Miete", "1", "MONATLICH", "RAUM", "2026-05", " ", null));
        assertThat(leer.bisMonat()).isNull();
    }

    @Test
    void kontonummerOptionalNurZiffernHoechstens20() {
        assertThat(FesteKostenEingabePruefung.pruefe(eingabe("Miete", "1", "MONATLICH", "RAUM", "2026-05", null, " "))
                .bwaKontonummer()).isNull();
        meldung(eingabe("Miete", "1", "MONATLICH", "RAUM", "2026-05", null, "1".repeat(21)),
                "Die Kontonummer darf höchstens 20 Ziffern haben.");
        meldung(eingabe("Miete", "1", "MONATLICH", "RAUM", "2026-05", null, "42'; --"),
                "Die Kontonummer darf höchstens 20 Ziffern haben.");
    }

    @Test
    void ohneEingabe() {
        assertThatThrownBy(() -> FesteKostenEingabePruefung.pruefe(null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte geben Sie an, wofür die Kosten sind.");
    }
}
