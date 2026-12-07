package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/** Filter der Mitarbeiter-Übersicht: Abteilung muss eine echte ID sein, alles andere ist optional. */
class MitarbeiterFilterTest {

    @ParameterizedTest
    @ValueSource(longs = { 0L, -1L, Long.MIN_VALUE })
    void abteilungKleinerEinsIstUngueltig(long abteilungId) {
        assertThatThrownBy(() -> new MitarbeiterFilter(null, abteilungId, null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Ungültige Abteilung.");
    }

    @Test
    void ohneAngabenSindAlleGemeint() {
        assertThat(MitarbeiterFilter.ALLE).isEqualTo(new MitarbeiterFilter(null, null, null));
        assertThat(new MitarbeiterFilter("Max", Long.MAX_VALUE, false).abteilungId()).isEqualTo(Long.MAX_VALUE);
    }
}
