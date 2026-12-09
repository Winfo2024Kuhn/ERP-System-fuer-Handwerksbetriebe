package org.example.kalkulationsprogramm.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VerrechnungseinheitTest {

    @ParameterizedTest
    @CsvSource({ "LAUFENDE_METER, m", "QUADRATMETER, m²", "KILOGRAMM, kg", "STUECK, Stk" })
    void kurzformIstDieUeblicheAbkuerzung(Verrechnungseinheit einheit, String kurzform) {
        assertThat(einheit.kurzform()).isEqualTo(kurzform);
    }
}
