package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class UrlaubsantragTexteTest {

    @ParameterizedTest
    @CsvSource({
            "URLAUB,        Dein Urlaub,        hast du schon Urlaub beantragt",
            "KRANKHEIT,     Deine Krankmeldung, hast du dich schon krankgemeldet",
            "FORTBILDUNG,   Deine Fortbildung,  hast du schon eine Fortbildung beantragt",
            "ZEITAUSGLEICH, Dein Zeitausgleich, hast du schon Zeitausgleich beantragt",
            "ARBEIT,        Dein Antrag,        hast du schon etwas beantragt" })
    void jeArt(Urlaubsantrag.Typ typ, String artikel, String beantragt) {
        Urlaubsantrag antrag = new Urlaubsantrag();
        antrag.setTyp(typ);
        antrag.setVonDatum(LocalDate.of(2026, 8, 3));
        antrag.setBisDatum(LocalDate.of(2026, 8, 14));

        assertThat(UrlaubsantragTexte.antragMitArtikel(typ)).isEqualTo(artikel);
        assertThat(UrlaubsantragTexte.schonBeantragt(antrag))
                .isEqualTo("In diesem Zeitraum " + beantragt + " (03.08.2026 bis 14.08.2026).");
    }

    @Test
    void ohneArt() {
        assertThat(UrlaubsantragTexte.antragMitArtikel(null)).isEqualTo("Dein Urlaub");
    }
}
