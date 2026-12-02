package org.example.kalkulationsprogramm.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MonatsSaldoZeitausgleichTest {

    @Test
    void neuerStandFuehrtZeitausgleichAusserhalbDerIstGutschrift() {
        MonatsSaldo saldo = mitDetails("29.75", "6");

        assertThat(saldo.zeitausgleichAusserhalbAbwesenheit()).isEqualByComparingTo("6");
        assertThat(saldo.getGesamtIst()).isEqualByComparingTo("129.75");
    }

    @Test
    void alterAbschlussEnthieltZeitausgleichNochInDerSumme() {
        assertThat(mitDetails("35.75", "6").zeitausgleichAusserhalbAbwesenheit()).isZero();
    }

    @Test
    void ohneAufteilungOderOhneZeitausgleichNichts() {
        MonatsSaldo ohne = new MonatsSaldo();
        ohne.setAbwesenheitsStunden(new BigDecimal("8"));
        assertThat(ohne.zeitausgleichAusserhalbAbwesenheit()).isZero();
        assertThat(mitDetails("29.75", "0").zeitausgleichAusserhalbAbwesenheit()).isZero();
    }

    /** Urlaub 8,25 + Krank 7,50 + Krankengeld 4 + Wiedereingliederung 3 + Fortbildung 7 = 29,75 ohne Zeitausgleich. */
    private static MonatsSaldo mitDetails(String abwesenheit, String zeitausgleich) {
        MonatsSaldo s = new MonatsSaldo();
        s.setIstStunden(new BigDecimal("100"));
        s.setSollStunden(new BigDecimal("160"));
        s.setFeiertagsStunden(BigDecimal.ZERO);
        s.setKorrekturStunden(BigDecimal.ZERO);
        s.setAbwesenheitsStunden(new BigDecimal(abwesenheit));
        s.setUrlaubStunden(new BigDecimal("8.25"));
        s.setKrankheitStunden(new BigDecimal("7.50"));
        s.setKrankengeldStunden(new BigDecimal("4"));
        s.setWiedereingliederungStunden(new BigDecimal("3"));
        s.setFortbildungStunden(new BigDecimal("7"));
        s.setZeitausgleichStunden(new BigDecimal(zeitausgleich));
        return s;
    }
}
