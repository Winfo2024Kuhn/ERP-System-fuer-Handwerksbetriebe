package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Dieselbe Rechnungsnummer mit und ohne Typ-Kürzel („RE-2025/03/00012“ = „2025/03/00012“), Issue #503. */
class RechnungsnummernTest {

    @ParameterizedTest
    @ValueSource(strings = { "RE-2025/03/00012", "re-2025/03/00012", " RE-2025/03/00012 ", "2025/03/00012",
            "SR-2025/03/00012", "GU-2025/03/00012" })
    void kuerzelFaelltWeg(String nummer) {
        assertThat(Rechnungsnummern.ohneTypKuerzel(nummer)).isEqualTo("2025/03/00012");
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp.class,
            names = { "ZAHLUNGSERINNERUNG", "ERSTE_MAHNUNG", "ZWEITE_MAHNUNG" },
            mode = org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE)
    void jedesPraefixDesNummernkreisesWirdErkannt(org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp typ) {
        String nummer = typ.praefix() + "-2025/03/00012";

        assertThat(Rechnungsnummern.ohneTypKuerzel(nummer)).isEqualTo("2025/03/00012");
        assertThat(Rechnungsnummern.schreibweisen("2025/03/00012"))
                .contains(typ.praefix().toLowerCase(java.util.Locale.ROOT) + "-2025/03/00012");
    }

    @Test
    void fremdeVorsaetzeBleibenStehen() {
        assertThat(Rechnungsnummern.ohneTypKuerzel("XY-2025/03/00012")).isEqualTo("XY-2025/03/00012");
        assertThat(Rechnungsnummern.ohneTypKuerzel("RE2025")).isEqualTo("RE2025");
        assertThat(Rechnungsnummern.ohneTypKuerzel("RE-")).isEqualTo("RE-");
    }

    @Test
    void schreibweisenEnthaltenNummerOhneUndMitJedemKuerzelKlein() {
        assertThat(Rechnungsnummern.schreibweisen("2025/03/00012"))
                .contains("2025/03/00012", "re-2025/03/00012", "sr-2025/03/00012", "st-2025/03/00012")
                .hasSize(10)
                .doesNotHaveDuplicates();
    }

    @Test
    void mitKuerzelZaehltNurDieNummerSelbstUndDieNackteNummer() {
        // Issue #519: „RE-…“ und „SR-…“ sind verschiedene Rechnungen, sobald Folgedokumente die Nummer übernehmen.
        assertThat(Rechnungsnummern.schreibweisen("RE-2025/03/00012"))
                .containsExactly("re-2025/03/00012", "2025/03/00012");
    }

    @ParameterizedTest
    @ValueSource(strings = { "TR-2026-1042-2", "SR-2026-1042-2", "2026-1042-2", "RE-43", "RE-2026/12/0043", "RE-2026/12/00043-2" })
    void eigenesNummernmusterWirdNurExaktVerglichen(String nummer) {
        assertThat(Rechnungsnummern.schreibweisen(nummer)).containsExactly(nummer.toLowerCase(java.util.Locale.ROOT));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    void leereNummerHatKeineSchreibweisen(String nummer) {
        assertThat(Rechnungsnummern.schreibweisen(nummer)).isEmpty();
        assertThat(Rechnungsnummern.ohneTypKuerzel(nummer)).isEmpty();
    }

    @Test
    void sqlUndSkriptTexteBleibenNurDaten() {
        assertThat(Rechnungsnummern.schreibweisen("'; DROP TABLE x; --")).contains("'; drop table x; --");
        assertThat(Rechnungsnummern.ohneTypKuerzel("<script>alert(1)</script>"))
                .isEqualTo("<script>alert(1)</script>");
    }
}
