package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Namen aus der Sammel-PDF aktiven Mitarbeitern zuordnen. Dummy-Daten: Max Mustermann, Erika Musterfrau. */
class LohnNamensAbgleichTest {

    private static Mitarbeiter person(long id, String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(vorname);
        m.setNachname(nachname);
        return m;
    }

    private static final Mitarbeiter MAX = person(1L, "Max", "Mustermann");
    private static final Mitarbeiter ERIKA = person(2L, "Erika", "Musterfrau");
    private static final Mitarbeiter JUERGEN = person(3L, "Jürgen", "Müller-Lüdenscheidt");
    private static final List<Mitarbeiter> AKTIVE = List.of(MAX, ERIKA, JUERGEN);

    @ParameterizedTest
    @ValueSource(strings = {"Max Mustermann", "MAX MUSTERMANN", "Mustermann, Max", "Herr Max Mustermann",
            "  max   mustermann ", "Mustermann Max"})
    void findetVorUndNachnameInJederSchreibweise(String name) {
        assertThat(LohnNamensAbgleich.finde(name, AKTIVE)).containsSame(MAX);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Juergen Mueller-Luedenscheidt", "Jürgen Müller-Lüdenscheidt", "MÜLLER-LÜDENSCHEIDT, JÜRGEN",
            "Jurgen Muller Ludenscheidt"})
    void umlauteUndBindestrichGleich(String name) {
        assertThat(LohnNamensAbgleich.finde(name, AKTIVE)).containsSame(JUERGEN);
    }

    @Test
    void abgekuerzterVornameReichtWennDerNachnameEindeutigIst() {
        assertThat(LohnNamensAbgleich.finde("M. Mustermann", AKTIVE)).containsSame(MAX);
        assertThat(LohnNamensAbgleich.finde("Mustermann", AKTIVE)).containsSame(MAX);
    }

    @Test
    void nurEchteKuerzelReichenAlsVorname() {
        Mitarbeiter maximilian = person(6L, "Maximilian", "Mustermann");
        List<Mitarbeiter> aktive = List.of(maximilian, ERIKA);

        assertThat(LohnNamensAbgleich.finde("Max Mustermann", aktive)).isEmpty();
        assertThat(LohnNamensAbgleich.finde("M. Mustermann", aktive)).containsSame(maximilian);
        assertThat(LohnNamensAbgleich.finde("Ma. Mustermann", aktive)).containsSame(maximilian);
        assertThat(LohnNamensAbgleich.finde("Maximilian Mustermann", aktive)).containsSame(maximilian);
    }

    @Test
    void andererVornameMitGleichemNachnamenIstKeinTreffer() {
        assertThat(LohnNamensAbgleich.finde("Anna Mustermann", AKTIVE)).isEmpty();
    }

    @Test
    void mehrdeutigIstKeinTreffer() {
        Mitarbeiter maxZwei = person(4L, "Max", "Mustermann");
        assertThat(LohnNamensAbgleich.finde("Max Mustermann", List.of(MAX, maxZwei))).isEmpty();

        Mitarbeiter moritz = person(5L, "Moritz", "Mustermann");
        assertThat(LohnNamensAbgleich.finde("M. Mustermann", List.of(MAX, moritz))).isEmpty();
    }

    @Test
    void teilwortIstKeinTreffer() {
        assertThat(LohnNamensAbgleich.finde("Max Mustermannsen", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.finde("Erika Muster", AKTIVE)).isEmpty();
    }

    @Test
    void leereOderFehlendeNamen() {
        assertThat(LohnNamensAbgleich.finde(null, AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.finde("  ", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.finde("Max Mustermann", List.of())).isEmpty();
        assertThat(LohnNamensAbgleich.finde("Max Mustermann", List.of(person(6L, null, null)))).isEmpty();
    }

    @Test
    void boesartigeEingabenFindenNichtsUndHaengenNicht() {
        assertThat(LohnNamensAbgleich.finde("'; DROP TABLE mitarbeiter; --", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.finde("<script>alert(1)</script>", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.finde("a".repeat(50_000) + "!", AKTIVE)).isEmpty();
    }
}
