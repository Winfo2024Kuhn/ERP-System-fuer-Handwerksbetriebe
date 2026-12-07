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

    // --- Dateinamen (Rückfall des Steuerberater-Imports ohne KI-Antwort) ---

    @ParameterizedTest
    @ValueSource(strings = {"Lohnabrechnung_Mustermann_2026_05.pdf", "Mustermann2026-05.pdf",
            "2026.05 MUSTERMANN.PDF", "Lohn-Mustermann-Max.pdf"})
    void dateinameMitEindeutigemNachnamen(String dateiname) {
        assertThat(LohnNamensAbgleich.findeImDateinamen(dateiname, AKTIVE)).containsSame(MAX);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Mueller-Luedenscheidt_05_2026.pdf", "Müller_Lüdenscheidt_2026.pdf",
            "muller-ludenscheidt.pdf"})
    void dateinameMitUmlautSchreibweise(String dateiname) {
        assertThat(LohnNamensAbgleich.findeImDateinamen(dateiname, AKTIVE)).containsSame(JUERGEN);
    }

    @Test
    void dateinameMitTeilwortIstKeinTreffer() {
        assertThat(LohnNamensAbgleich.findeImDateinamen("Mustermannsen_2026_05.pdf", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("Muster_2026_05.pdf", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("Mueller_2026_05.pdf", AKTIVE)).isEmpty();
    }

    @Test
    void dateinameMehrdeutigNurMitVornameEindeutig() {
        Mitarbeiter moritz = person(5L, "Moritz", "Mustermann");
        List<Mitarbeiter> aktive = List.of(MAX, moritz, ERIKA);

        assertThat(LohnNamensAbgleich.findeImDateinamen("Lohn_Mustermann_2026_05.pdf", aktive)).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("Lohn_Mustermann_Moritz_2026_05.pdf", aktive))
                .containsSame(moritz);
        assertThat(LohnNamensAbgleich.findeImDateinamen("Lohn_Max_Moritz_Mustermann.pdf", aktive)).isEmpty();
    }

    @Test
    void dateinameMitZweiGleichenPersonenIstKeinTreffer() {
        Mitarbeiter maxZwei = person(4L, "Max", "Mustermann");
        assertThat(LohnNamensAbgleich.findeImDateinamen("Mustermann_Max_2026.pdf", List.of(MAX, maxZwei)))
                .isEmpty();
    }

    @Test
    void dateinameMitZweiVerschiedenenNachnamenIstKeinTreffer() {
        assertThat(LohnNamensAbgleich.findeImDateinamen("Mustermann_Musterfrau_2026.pdf", AKTIVE)).isEmpty();
    }

    @Test
    void dateinameLeerFehlendOderZuLang() {
        assertThat(LohnNamensAbgleich.findeImDateinamen(null, AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("  ", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("2026-05.pdf", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("Mustermann.pdf", List.of())).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("Mustermann.pdf", List.of(person(6L, "Max", null))))
                .isEmpty();
        String zuLang = "Mustermann_" + "x".repeat(LohnNamensAbgleich.MAX_DATEINAME_LAENGE) + ".pdf";
        assertThat(LohnNamensAbgleich.findeImDateinamen(zuLang, AKTIVE)).isEmpty();
    }

    @Test
    void dateinameGenauAnDerGrenzeZaehltNochEinZeichenMehrNicht() {
        String basis = "Mustermann_";
        String genau = basis + "x".repeat(LohnNamensAbgleich.MAX_DATEINAME_LAENGE - basis.length());
        assertThat(genau).hasSize(LohnNamensAbgleich.MAX_DATEINAME_LAENGE);
        assertThat(LohnNamensAbgleich.findeImDateinamen(genau, AKTIVE)).isPresent();
        assertThat(LohnNamensAbgleich.findeImDateinamen(genau + "x", AKTIVE)).isEmpty();
    }

    @Test
    void dateinameBoesartigFindetNichtsUndHaengtNicht() {
        assertThat(LohnNamensAbgleich.findeImDateinamen("'; DROP TABLE mitarbeiter; --.pdf", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("<script>alert(1)</script>.pdf", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("../../etc/passwd", AKTIVE)).isEmpty();
        assertThat(LohnNamensAbgleich.findeImDateinamen("a1".repeat(50_000), AKTIVE)).isEmpty();
    }
}
