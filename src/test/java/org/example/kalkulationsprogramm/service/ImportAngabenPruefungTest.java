package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.ImportRequest;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;

class ImportAngabenPruefungTest {

    @Test
    void grenzwerteUndMinusbetraegeGehenDurch() {
        var angaben = new ImportRequest();
        angaben.setDokumentNummer(" " + "x".repeat(50) + " ");
        angaben.setBetragNetto(new BigDecimal("-100.00"));
        angaben.setBetragBrutto(new BigDecimal("9999999999.99"));
        angaben.setMwstSatz(new BigDecimal("100"));
        angaben.setSkontoProzent(BigDecimal.ZERO);
        angaben.setSkontoTage(0);

        ImportAngabenPruefung.pruefe(angaben);

        assertThat(angaben.getDokumentNummer()).hasSize(50);
        assertThat(angaben.getBetragNetto()).isEqualByComparingTo("-100.00");
    }

    /** PostgreSQL nimmt das Null-Zeichen nicht an, leerer Text ist keine Angabe. */
    @Test
    void steuerzeichenFallenWegUndLeerWirdNull() {
        var angaben = new ImportRequest();
        angaben.setDokumentNummer("RE\u00001");
        angaben.setBestellnummer("  ");
        angaben.setReferenzNummer("'; DROP TABLE lieferanten; --");

        ImportAngabenPruefung.pruefe(angaben);

        assertThat(angaben.getDokumentNummer()).isEqualTo("RE1");
        assertThat(angaben.getBestellnummer()).isNull();
        assertThat(angaben.getReferenzNummer()).isEqualTo("'; DROP TABLE lieferanten; --");
    }

    @Test
    void zuLangNenntFeldUndGrenze() {
        var angaben = new ImportRequest();
        angaben.setBestellnummer("x".repeat(51));

        assertThatThrownBy(() -> ImportAngabenPruefung.pruefe(angaben)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die Bestellnummer darf höchstens 50 Zeichen lang sein.");
    }
}
