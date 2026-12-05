package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.example.kalkulationsprogramm.dto.Projekt.FehlendeLohnabrechnungDto;
import org.example.kalkulationsprogramm.repository.LohnpflichtigePerson;
import org.example.kalkulationsprogramm.repository.MitarbeiterMonat;
import org.junit.jupiter.api.Test;

/** Welche Lohnabrechnung fehlt – je Mitarbeiter und Monat. Dummy-Daten: Max und Erika Mustermann. */
class FehlendeLohnabrechnungenTest {

    private static final LohnpflichtigePerson MAX = new LohnpflichtigePerson(1L, "Max", "Mustermann", null);
    private static final LohnpflichtigePerson ERIKA = new LohnpflichtigePerson(2L, "Erika", "Mustermann", null);
    /** „Heute“ ist im Mai 2026: Januar bis April sind vorbei. */
    private static final YearMonth MAI_2026 = YearMonth.of(2026, 5);

    private static MitarbeiterMonat mm(long id, int monat) {
        return new MitarbeiterMonat(id, monat);
    }

    @Test
    void jederVergangeneMonatOhneAbrechnungFehltJeMitarbeiter() {
        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2026, null, MAI_2026,
                List.of(MAX, ERIKA), List.of(mm(1, 1), mm(1, 2), mm(1, 3), mm(1, 4), mm(2, 1), mm(2, 3)), List.of());

        assertThat(e.fehlend()).extracting(FehlendeLohnabrechnungDto::mitarbeiterId, FehlendeLohnabrechnungDto::monat)
                .containsExactly(tuple(2L, 2), tuple(2L, 4));
        assertThat(e.fehlend().get(0).mitarbeiterName()).isEqualTo("Erika Mustermann");
        assertThat(e.fehlend().get(0).jahr()).isEqualTo(2026);
        assertThat(e.keineLohnabrechnungenImJahr()).isFalse();
    }

    @Test
    void auchMonateVorDerErstenAbrechnungDesJahresFehlenImLaufendenJahr() {
        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2026, null, MAI_2026,
                List.of(MAX), List.of(), List.of());

        assertThat(e.fehlend()).extracting(FehlendeLohnabrechnungDto::monat).containsExactly(1, 2, 3, 4);
        assertThat(e.keineLohnabrechnungenImJahr()).isFalse();
    }

    @Test
    void sortiertNachMonatDannName() {
        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2026, 2, MAI_2026,
                List.of(MAX, ERIKA), List.of(), List.of());

        assertThat(e.fehlend()).extracting(FehlendeLohnabrechnungDto::mitarbeiterName, FehlendeLohnabrechnungDto::monat)
                .containsExactly(tuple("Erika Mustermann", 1), tuple("Max Mustermann", 1),
                        tuple("Erika Mustermann", 2), tuple("Max Mustermann", 2));
    }

    @Test
    void monatsfilterBegrenztAufJanuarBisMonat() {
        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2026, 2, MAI_2026,
                List.of(MAX), List.of(), List.of());

        assertThat(e.fehlend()).extracting(FehlendeLohnabrechnungDto::monat).containsExactly(1, 2);
    }

    @Test
    void laufenderUndZukuenftigeMonateFehlenNie() {
        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2026, null, YearMonth.of(2026, 1),
                List.of(MAX), List.of(), List.of());

        assertThat(e.fehlend()).isEmpty();
    }

    @Test
    void vorDemEintrittFehltNichtsImEintrittsmonatSchon() {
        LohnpflichtigePerson neu = new LohnpflichtigePerson(3L, "Max", "Mustermann", LocalDate.of(2026, 3, 15));

        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2026, null, MAI_2026,
                List.of(neu), List.of(), List.of());

        assertThat(e.fehlend()).extracting(FehlendeLohnabrechnungDto::monat).containsExactly(3, 4);
    }

    @Test
    void keinLohnVermerkNimmtDenMonatHeraus() {
        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2026, null, MAI_2026,
                List.of(MAX), List.of(mm(1, 1), mm(1, 2)), List.of(mm(1, 3)));

        assertThat(e.fehlend()).extracting(FehlendeLohnabrechnungDto::monat).containsExactly(4);
    }

    @Test
    void vergangenesJahrOhneJedeAbrechnungMeldetNurDenHinweis() {
        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2024, null, MAI_2026,
                List.of(MAX, ERIKA), List.of(), List.of());

        assertThat(e.keineLohnabrechnungenImJahr()).isTrue();
        assertThat(e.fehlend()).isEmpty();
    }

    @Test
    void vergangenesJahrMitAbrechnungenMeldetDieLuecken() {
        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2025, null, MAI_2026,
                List.of(MAX), List.of(mm(1, 12)), List.of());

        assertThat(e.keineLohnabrechnungenImJahr()).isFalse();
        assertThat(e.fehlend()).extracting(FehlendeLohnabrechnungDto::monat)
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11);
    }

    @Test
    void abrechnungEinesAnderenMitarbeitersZaehltFuerDenHinweisImVorjahr() {
        // Die Abrechnung gehört jemandem, der heute nicht mehr lohnpflichtig ist (z. B. ausgeschieden).
        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2025, 1, MAI_2026,
                List.of(MAX), List.of(mm(99, 6)), List.of());

        assertThat(e.keineLohnabrechnungenImJahr()).isFalse();
        assertThat(e.fehlend()).extracting(FehlendeLohnabrechnungDto::monat).containsExactly(1);
    }

    @Test
    void ohneVornameOderNachnameKeinNullImNamen() {
        LohnpflichtigePerson ohneVorname = new LohnpflichtigePerson(4L, null, "Mustermann", null);

        FehlendeLohnabrechnungen.Ergebnis e = FehlendeLohnabrechnungen.pruefe(2026, 1, MAI_2026,
                List.of(ohneVorname), List.of(), List.of());

        assertThat(e.fehlend().get(0).mitarbeiterName()).isEqualTo("Mustermann");
    }
}
