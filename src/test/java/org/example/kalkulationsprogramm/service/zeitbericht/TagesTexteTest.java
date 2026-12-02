package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.domain.KorrekturTyp;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Abwesend;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TagesTexteTest {

    private static final LocalDate MO = LocalDate.of(2026, 11, 2);

    @Test
    void halberUrlaubstag() {
        Tag tag = tag("7", "3.50", List.of(new Abwesend(Abwesenheitsart.URLAUB, d("3.50"), d("0.5"))), null, "0");

        assertThat(TagesTexte.abwesenheit(tag)).isEqualTo("Urlaub 3,50");
        assertThat(TagesTexte.hinweise(tag, List.of())).containsExactly("Urlaub ½ Tag");
    }

    @Test
    void feiertagGehtVorUndNenntDenNamen() {
        Tag voll = tag("7", "0", List.of(), "Allerheiligen", "7");
        Tag halb = tag("7", "3.50", List.of(), "Heiligabend", "3.50");
        Tag wochenende = tag("0", "0", List.of(), "Ostersonntag", "0");
        Tag mitUrlaub = tag("7", "0", List.of(new Abwesend(Abwesenheitsart.URLAUB, d("7"), d("1"))), "Allerheiligen",
                "7");

        assertThat(TagesTexte.abwesenheit(voll)).isEqualTo("Feiertag 7,00");
        assertThat(TagesTexte.hinweise(voll, List.of())).containsExactly("Allerheiligen: zählt wie gearbeitet");
        assertThat(TagesTexte.hinweise(halb, List.of())).containsExactly("Heiligabend: halber Feiertag");
        assertThat(TagesTexte.abwesenheit(wochenende)).isEqualTo("Feiertag");
        assertThat(TagesTexte.hinweise(wochenende, List.of())).containsExactly("Ostersonntag");
        // In der Spalte nur die Stunden der genannten Art, die andere Abwesenheit mit ihren Stunden im Hinweis
        assertThat(TagesTexte.abwesenheit(mitUrlaub)).isEqualTo("Feiertag 7,00");
        assertThat(TagesTexte.hinweise(mitUrlaub, List.of()))
                .containsExactly("Allerheiligen: zählt wie gearbeitet", "Urlaub 1 Tag (7,00)");
    }

    @Test
    void krankUndWeitereAbwesenheitenMitStunden() {
        Tag krank = tag("7", "0", List.of(new Abwesend(Abwesenheitsart.KRANK, d("7"), d("0"))), null, "0");
        Tag beides = tag("8", "0", List.of(new Abwesend(Abwesenheitsart.URLAUB, d("4"), d("0.5")),
                new Abwesend(Abwesenheitsart.KRANK, d("4"), d("0"))), null, "0");

        assertThat(TagesTexte.abwesenheit(krank)).isEqualTo("Krank 7,00");
        assertThat(TagesTexte.hinweise(krank, List.of())).isEmpty();
        assertThat(TagesTexte.abwesenheit(beides)).isEqualTo("Urlaub 4,00");
        assertThat(TagesTexte.hinweise(beides, List.of())).containsExactly("Urlaub ½ Tag", "Krank 4,00");
    }

    @Test
    void zeitausgleichOhneGutschrift() {
        Tag tag = tag("7", "0", List.of(new Abwesend(Abwesenheitsart.ZEITAUSGLEICH, d("7"), d("0"))), null, "0");

        assertThat(TagesTexte.abwesenheit(tag)).isEqualTo("Zeitausgleich");
        assertThat(TagesTexte.hinweise(tag, List.of())).containsExactly("Zeitausgleich: baut Überstunden ab");
    }

    @Test
    void keinEintragAnEinemArbeitstag() {
        assertThat(TagesTexte.hinweise(tag("7", "0", List.of(), null, "0"), List.of()))
                .containsExactly("Kein Eintrag an einem Arbeitstag");
        assertThat(TagesTexte.hinweise(tag("0", "0", List.of(), null, "0"), List.of())).isEmpty();
        assertThat(TagesTexte.hinweise(tag("7", "7", List.of(), null, "0"), List.of())).isEmpty();
        assertThat(TagesTexte.abwesenheit(tag("7", "7", List.of(), null, "0"))).isEmpty();
    }

    @Test
    void korrekturenDesTagesMitGrundUndWert() {
        var korrekturen = List.of(
                new Korrektur(MO, KorrekturTyp.STUNDEN, d("1.50"), "Musterfahrt"),
                new Korrektur(MO, KorrekturTyp.URLAUB, d("17"), null),
                new Korrektur(MO, KorrekturTyp.STUNDEN, d("-2"), "x".repeat(200)));

        List<String> hinweise = TagesTexte.hinweise(tag("0", "0", List.of(), null, "0"), korrekturen);

        // Der Grund steht nur einmal im PDF: in „Korrekturen im Zeitraum“ (oberhalb der Tagesliste)
        assertThat(hinweise).containsExactly("Korrektur +1,50 (siehe Übersicht)", "Urlaubskorrektur +17 Tage (siehe Übersicht)",
                "Korrektur -2,00 (siehe Übersicht)");
    }

    @Test
    void jedeZeileGehtAuf() {
        Tag tag = tag("7", "3.50", List.of(new Abwesend(Abwesenheitsart.URLAUB, d("3.50"), d("0.5"))), null, "0");

        assertThat(tag.arbeit().add(tag.gutschrift()).subtract(tag.soll())).isEqualByComparingTo(tag.differenz());
    }

    private static Tag tag(String soll, String arbeit, List<Abwesend> abw, String feiertag, String feiertagStunden) {
        return new Tag(MO, d(soll), d(arbeit), abw, feiertag, d(feiertagStunden));
    }

    private static BigDecimal d(String wert) {
        return new BigDecimal(wert);
    }
}
