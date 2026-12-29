package org.example.kalkulationsprogramm.service.scan;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Ähnliche Lieferantennamen: nur für Vorschläge, nie für die automatische Zuordnung. */
class LieferantNamensvergleichTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Stadtwerke Muster | Stadtwerke Muster GmbH",
            "Stadtwerke Muster GmbH & Co. KG | STADTWERKE MUSTER",
            "Müller Stahl e.K. | Mueller-Stahl",
            "Stahl-Handel Muster | Stahlhandel Muster AG",
            "Beispiel UG (haftungsbeschränkt) | Beispiel"})
    void gleicherKernGiltAlsGleich(String gelesen, String stammdaten) {
        assertThat(LieferantNamensvergleich.punkte(gelesen, stammdaten)).isEqualTo(100);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Muster Werkzeuge Niederlassung Nord | Muster Werkzeuge GmbH",
            "Stahlhandel Mustr | Stahlhandel Muster"})
    void aehnlichIstSchwaecherAlsGleich(String gelesen, String stammdaten) {
        assertThat(LieferantNamensvergleich.punkte(gelesen, stammdaten)).isBetween(1, 99);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Stadtwerke Muster | Stadtwerke Beispiel",
            "Stahlhandel Muster | Baumarkt Probe",
            "GmbH & Co. KG | Muster GmbH & Co. KG",
            "AB | Abraham Muster"})
    void anderesIstKeinVorschlag(String gelesen, String stammdaten) {
        assertThat(LieferantNamensvergleich.punkte(gelesen, stammdaten)).isZero();
    }

    @Test
    void leereUndSehrLangeNamenSindUnkritisch() {
        assertThat(LieferantNamensvergleich.punkte(null, "Muster")).isZero();
        assertThat(LieferantNamensvergleich.punkte("Muster", " ")).isZero();
        Assertions.assertTimeout(Duration.ofSeconds(1),
                () -> LieferantNamensvergleich.punkte("a-".repeat(50_000), "b.".repeat(50_000)));
    }
}
