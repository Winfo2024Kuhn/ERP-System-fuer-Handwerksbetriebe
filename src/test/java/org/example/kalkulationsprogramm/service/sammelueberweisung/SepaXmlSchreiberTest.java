package org.example.kalkulationsprogramm.service.sammelueberweisung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

class SepaXmlSchreiberTest {

    private final SepaSchemaPruefung schema = new SepaSchemaPruefung();

    private SepaAuftrag auftrag(String auftraggeberBic, List<SepaAuftrag.Ueberweisung> ueberweisungen) {
        return new SepaAuftrag("SU20261220101500ABCDEF12", LocalDateTime.of(2026, 12, 20, 10, 15),
                LocalDate.of(2026, 12, 22), "Max Mustermann Metallbau", "DE89370400440532013000",
                auftraggeberBic, ueberweisungen);
    }

    private SepaAuftrag.Ueberweisung posten(String betrag, String bic) {
        return new SepaAuftrag.Ueberweisung("RE-123", new BigDecimal(betrag), "Muster GmbH",
                "DE02120300000000202051", bic, "RE-123 Kd-Nr 4711");
    }

    @Test
    void erzeugtGueltigePain001NachXsd() {
        byte[] xml = SepaXmlSchreiber.schreibe(auftrag("COBADEFFXXX",
                List.of(posten("1166.20", "BYLADEM1001"), posten("50.00", null))));

        schema.pruefe(xml);
        String text = new String(xml, StandardCharsets.UTF_8);
        assertThat(text).contains("urn:iso:std:iso:20022:tech:xsd:pain.001.001.09")
                .contains("<NbOfTxs>2</NbOfTxs>")
                .contains("<CtrlSum>1216.20</CtrlSum>")
                .contains("<InstdAmt Ccy=\"EUR\">1166.20</InstdAmt>")
                .contains("<Dt>2026-12-22</Dt>")
                .contains("<BICFI>BYLADEM1001</BICFI>")
                .contains("<Ustrd>RE-123 Kd-Nr 4711</Ustrd>")
                .contains("<ChrgBr>SLEV</ChrgBr>");
    }

    @Test
    void ohneEigenenBicGiltNotProvided() {
        byte[] xml = SepaXmlSchreiber.schreibe(auftrag(null, List.of(posten("10.00", null))));

        schema.pruefe(xml);
        assertThat(new String(xml, StandardCharsets.UTF_8)).contains("<Id>NOTPROVIDED</Id>");
    }

    @Test
    void sonderzeichenWerdenNichtAlsMarkupGeschrieben() {
        var boese = new SepaAuftrag.Ueberweisung("RE-1", new BigDecimal("1.00"), "<b>Müller</b> & Co",
                "DE02120300000000202051", null, "RE-1 ' OR 1=1 --");
        byte[] xml = SepaXmlSchreiber.schreibe(auftrag(null, List.of(boese)));

        schema.pruefe(xml);
        String text = new String(xml, StandardCharsets.UTF_8);
        assertThat(text).doesNotContain("<b>").contains("<Nm>b Mueller /b + Co</Nm>");
    }

    @Test
    void schemaPruefungLehntUngueltigesAb() {
        byte[] kaputt = "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pain.001.001.09\"/>"
                .getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> schema.pruefe(kaputt)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void schemaPruefungLaedtKeineExternenEntitaeten() {
        byte[] xxe = ("<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pain.001.001.09\">&x;</Document>")
                .getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> schema.pruefe(xxe)).isInstanceOf(IllegalStateException.class);
    }
}
