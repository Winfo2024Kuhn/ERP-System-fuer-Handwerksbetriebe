package org.example.kalkulationsprogramm.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.BankverbindungQuelle;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.json.JsonMapper;

/** Bankkonto auf dem Weg zum Browser und zurück (Dummy-IBAN). */
class BankkontoDtoTest {

    private static final String IBAN = "DE02120300000000202051";

    @Test
    void hinUndZurueckBleibtGleich() {
        var gelesen = new GelesenesBankkonto(IBAN, "BYLADEM1001", "Max Mustermann", BankverbindungQuelle.XRECHNUNG);
        assertThat(BankkontoDto.alsGelesen(BankkontoDto.von(gelesen))).isEqualTo(gelesen);
        assertThat(BankkontoDto.von(null)).isNull();
        assertThat(BankkontoDto.alsGelesen(null)).isNull();
    }

    /** Der Browser darf sich nicht als „von Hand“ ausgeben und Unsinn darf den Import nicht stoppen. */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "HAND", "zugferd ", "'; DROP TABLE lieferant_bankverbindung; --", "<script>alert(1)</script>" })
    void unbekannteQuelleGiltAlsKi(String quelle) {
        assertThat(BankkontoDto.alsGelesen(new BankkontoDto(IBAN, null, null, quelle)).quelle())
                .isEqualTo(BankverbindungQuelle.KI);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void ohneIbanKeinKonto(String iban) {
        assertThat(BankkontoDto.alsGelesen(new BankkontoDto(iban, "BYLADEM1001", "Max Mustermann", "KI"))).isNull();
    }

    @Test
    void importRequestLiestUndUeberliestDasFeld() throws Exception {
        var mapper = JsonMapper.builder().build();
        var mit = mapper.readValue("{\"bankkonto\":{\"iban\":\"" + IBAN + "\",\"quelle\":\"QUATSCH\"}}",
                LieferantDokumentDto.ImportRequest.class);
        assertThat(mit.getBankkonto()).isEqualTo(new BankkontoDto(IBAN, null, null, "QUATSCH"));
        assertThat(mapper.readValue("{}", LieferantDokumentDto.ImportRequest.class).getBankkonto()).isNull();
    }
}
