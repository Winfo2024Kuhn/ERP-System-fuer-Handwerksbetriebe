package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class ERechnungBankverbindungTest {

    private String lade(String datei) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/erechnung/" + datei)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void liestIbanUndKontoinhaberAusCii() throws IOException {
        var konto = ERechnungBankverbindung.ausXml(lade("xrechnung-cii.xml")).orElseThrow();

        assertThat(konto.iban()).isEqualTo("DE02120300000000202051");
        assertThat(konto.kontoinhaber()).isEqualTo("Musterlieferant GmbH");
    }

    @Test
    void liestIbanAusUbl() throws IOException {
        var konto = ERechnungBankverbindung.ausXml(lade("xrechnung-ubl.xml")).orElseThrow();

        assertThat(konto.iban()).isEqualTo("DE02120300000000202051");
    }

    @Test
    void ohneIbanLeer() {
        String xml = "<rsm:CrossIndustryInvoice xmlns:rsm=\"urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100\"/>";

        assertThat(ERechnungBankverbindung.ausXml(xml)).isEmpty();
    }

    @Test
    void kaputteOderFremdeXmlLeer() {
        assertThat(ERechnungBankverbindung.ausXml(null)).isEmpty();
        assertThat(ERechnungBankverbindung.ausXml("<a>")).isEmpty();
        assertThat(ERechnungBankverbindung.ausXml("<a/>")).isEmpty();
        assertThat(ERechnungBankverbindung.ausXml(
                "<!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><a>&x;</a>")).isEmpty();
    }
}
