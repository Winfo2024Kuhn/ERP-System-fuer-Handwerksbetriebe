package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.service.erechnung.ERechnungInhalt.Position;
import org.example.kalkulationsprogramm.util.SicheresXml;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ERechnungLeserTest {

    private ERechnungInhalt lies(String datei) throws Exception {
        try (var in = getClass().getResourceAsStream("/erechnung/" + datei)) {
            return ERechnungLeser.lies(SicheresXml.parse(in.readAllBytes()).getDocumentElement());
        }
    }

    private static ERechnungInhalt liesText(String xml) throws Exception {
        return ERechnungLeser.lies(SicheresXml.parse(xml.getBytes(StandardCharsets.UTF_8)).getDocumentElement());
    }

    @ParameterizedTest
    @CsvSource({ "xrechnung-cii.xml,RE-2026-0814", "xrechnung-ubl.xml,RE-2026-0915" })
    @DisplayName("CII und UBL liefern denselben Inhalt: Parteien, Positionen, Summen, Zahlung")
    void beideSchreibweisen(String datei, String nummer) throws Exception {
        ERechnungInhalt rechnung = lies(datei);

        assertThat(rechnung.art()).isEqualTo("Rechnung");
        assertThat(rechnung.nummer()).isEqualTo(nummer);
        assertThat(rechnung.datum()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(rechnung.faellig()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(rechnung.waehrung()).isEqualTo("EUR");
        assertThat(rechnung.verkaeufer().name()).isEqualTo("Musterlieferant GmbH");
        assertThat(rechnung.verkaeufer().anschrift()).contains("80331 München");
        assertThat(rechnung.verkaeufer().ustId()).isEqualTo("DE123456789");
        assertThat(rechnung.verkaeufer().ansprechpartner()).isEqualTo("Erika Musterfrau");
        assertThat(rechnung.kaeufer().name()).isEqualTo("Schlosserei Max Mustermann");
        assertThat(rechnung.kaeufer().anschrift()).contains("97070 Würzburg");
        assertThat(rechnung.hinweise()).singleElement().asString().contains("Müllerstraße");
        assertThat(rechnung.positionen()).hasSize(2);
        Position erste = rechnung.positionen().get(0);
        assertThat(erste.nr()).isEqualTo("1");
        assertThat(erste.bezeichnung()).startsWith("Flachstahl");
        assertThat(erste.details()).contains("Art.-Nr.: FL-40x8");
        assertThat(erste.menge()).isEqualByComparingTo("10");
        assertThat(erste.einheit()).isEqualTo("Stk");
        assertThat(erste.einzelpreis()).isEqualByComparingTo("24.50");
        assertThat(erste.gesamt()).isEqualByComparingTo("245.00");
        assertThat(erste.ustSatz()).isEqualByComparingTo("19");
        assertThat(rechnung.summen().netto()).isEqualByComparingTo("300.00");
        assertThat(rechnung.summen().steuer()).isEqualByComparingTo("57.00");
        assertThat(rechnung.summen().brutto()).isEqualByComparingTo("357.00");
        assertThat(rechnung.summen().zahlbetrag()).isEqualByComparingTo("357.00");
        assertThat(rechnung.steuern()).singleElement()
                .satisfies(steuer -> assertThat(steuer.betrag()).isEqualByComparingTo("57.00"));
        assertThat(rechnung.zahlung().art()).isEqualTo("SEPA-Überweisung");
        assertThat(rechnung.zahlung().iban()).isEqualTo("DE02 1203 0000 0000 2020 51");
        assertThat(rechnung.zahlung().kontoinhaber()).isEqualTo("Musterlieferant GmbH");
        assertThat(rechnung.zahlung().bedingungen()).containsExactly("Zahlbar innerhalb von 14 Tagen ohne Abzug.");
        assertThat(rechnung.bezuege()).extracting("name").contains("Ihr Zeichen");
    }

    @Test
    @DisplayName("Werkstatt-Rechnung (UBL): Kürzel-Bemerkungen, Skonto-Zeile, mehrzeilige Namen, Eigenschaften")
    void werkstattRechnung() throws Exception {
        ERechnungInhalt rechnung = lies("xrechnung-ubl-werkstatt.xml");

        assertThat(rechnung.nummer()).isEqualTo("WS-2026-0042");
        assertThat(rechnung.datum()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(rechnung.faellig()).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(rechnung.lieferdatum()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(rechnung.verkaeufer().name()).isEqualTo("Musterwerkstatt GmbH");
        assertThat(rechnung.verkaeufer().zusatz()).isEqualTo("Musterwerkstatt");
        assertThat(rechnung.hinweise()).containsExactly(
                "Fahrzeug: Transporter Muster 2.0, Erstzulassung 03/2021",
                "Nächste Hauptuntersuchung: 06/2027",
                "Vielen Dank für Ihren Auftrag.\nWir wünschen gute Fahrt.");
        assertThat(rechnung.zahlung().bedingungen()).containsExactly(
                "2 % Skonto bei Zahlung innerhalb von 7 Tagen", "Zahlbar bis 16.12.2026 ohne Abzug.");
        assertThat(rechnung.zahlung().bic()).isEqualTo("BYLADEM1001");
        assertThat(rechnung.zahlung().verwendungszweck()).isEqualTo("WS-2026-0042");
        assertThat(rechnung.bezuege()).extracting("name", "wert").contains(
                org.assertj.core.groups.Tuple.tuple("Kundennummer", "K-10042"));
        assertThat(rechnung.positionen()).extracting(Position::gesamt)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("36.98"), new BigDecimal("226.90"), new BigDecimal("5.90"),
                        new BigDecimal("5.04"));
        Position oelwechsel = rechnung.positionen().get(0);
        assertThat(oelwechsel.bezeichnung())
                .isEqualTo("Ölwechsel mit Filter\nMotoröl 5W-30, 4,5 Liter\ninkl. Altölentsorgung");
        assertThat(oelwechsel.details()).containsExactly("Kennzeichen: WÜ-XX 1234", "Kilometerstand: 84.500");
        assertThat(rechnung.positionen().get(1).menge()).isEqualByComparingTo("2.5");
        assertThat(rechnung.positionen().get(1).einheit()).isEqualTo("Std");
        assertThat(rechnung.positionen().get(3).details()).containsExactly("Hersteller: Muster & Söhne");
        assertThat(rechnung.summen().netto()).isEqualByComparingTo("274.82");
        assertThat(rechnung.summen().brutto()).isEqualByComparingTo("327.04");
    }

    @Test
    @DisplayName("UBL-Gutschrift: CreditNoteLine und CreditedQuantity, Art „Gutschrift“")
    void gutschrift() throws Exception {
        ERechnungInhalt rechnung = liesText("""
                <CreditNote xmlns="urn:oasis:names:specification:ubl:schema:xsd:CreditNote-2"
                    xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2"
                    xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2">
                  <cbc:ID>GS-1</cbc:ID>
                  <cac:CreditNoteLine>
                    <cbc:ID>1</cbc:ID>
                    <cbc:CreditedQuantity unitCode="KGM">3</cbc:CreditedQuantity>
                    <cbc:LineExtensionAmount>12.00</cbc:LineExtensionAmount>
                    <cac:Item><cbc:Name>Rückgabe Schweißdraht</cbc:Name></cac:Item>
                  </cac:CreditNoteLine>
                </CreditNote>
                """);

        assertThat(rechnung.art()).isEqualTo("Gutschrift");
        assertThat(rechnung.positionen()).singleElement().satisfies(position -> {
            assertThat(position.menge()).isEqualByComparingTo("3");
            assertThat(position.einheit()).isEqualTo("kg");
        });
    }

    @Test
    @DisplayName("CII mit Nachlass, Lieferort im Ausland, Lastschrift und Steuernummer")
    void ciiMitNachlass() throws Exception {
        ERechnungInhalt rechnung = liesText("""
                <rsm:CrossIndustryInvoice xmlns:rsm="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100"
                    xmlns:ram="urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100"
                    xmlns:udt="urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100">
                  <rsm:ExchangedDocument><ram:ID>RE-7</ram:ID><ram:TypeCode>384</ram:TypeCode></rsm:ExchangedDocument>
                  <rsm:SupplyChainTradeTransaction>
                    <ram:IncludedSupplyChainTradeLineItem>
                      <ram:AssociatedDocumentLineDocument><ram:LineID>1</ram:LineID></ram:AssociatedDocumentLineDocument>
                      <ram:SpecifiedTradeProduct><ram:Name>Rundrohr</ram:Name></ram:SpecifiedTradeProduct>
                      <ram:SpecifiedLineTradeAgreement><ram:NetPriceProductTradePrice>
                        <ram:ChargeAmount>120.00</ram:ChargeAmount><ram:BasisQuantity unitCode="MTR">100</ram:BasisQuantity>
                      </ram:NetPriceProductTradePrice></ram:SpecifiedLineTradeAgreement>
                      <ram:SpecifiedLineTradeSettlement>
                        <ram:SpecifiedTradeAllowanceCharge>
                          <ram:ChargeIndicator><udt:Indicator>false</udt:Indicator></ram:ChargeIndicator>
                          <ram:CalculationPercent>5</ram:CalculationPercent>
                          <ram:ActualAmount>6.00</ram:ActualAmount>
                        </ram:SpecifiedTradeAllowanceCharge>
                      </ram:SpecifiedLineTradeSettlement>
                    </ram:IncludedSupplyChainTradeLineItem>
                    <ram:ApplicableHeaderTradeAgreement>
                      <ram:SellerTradeParty><ram:Name>Musterlieferant GmbH</ram:Name>
                        <ram:SpecifiedTaxRegistration><ram:ID schemeID="FC">201/113/40209</ram:ID></ram:SpecifiedTaxRegistration>
                      </ram:SellerTradeParty>
                    </ram:ApplicableHeaderTradeAgreement>
                    <ram:ApplicableHeaderTradeDelivery>
                      <ram:ShipToTradeParty><ram:Name>Baustelle Muster</ram:Name><ram:PostalTradeAddress>
                        <ram:PostcodeCode>5020</ram:PostcodeCode><ram:CityName>Salzburg</ram:CityName><ram:CountryID>at</ram:CountryID>
                      </ram:PostalTradeAddress></ram:ShipToTradeParty>
                    </ram:ApplicableHeaderTradeDelivery>
                    <ram:ApplicableHeaderTradeSettlement>
                      <ram:CreditorReferenceID>DE98ZZZ09999999999</ram:CreditorReferenceID>
                      <ram:SpecifiedTradeSettlementPaymentMeans><ram:TypeCode>59</ram:TypeCode></ram:SpecifiedTradeSettlementPaymentMeans>
                      <ram:SpecifiedTradeAllowanceCharge>
                        <ram:ChargeIndicator><udt:Indicator>true</udt:Indicator></ram:ChargeIndicator>
                        <ram:ActualAmount>9.90</ram:ActualAmount><ram:Reason>Fracht</ram:Reason>
                      </ram:SpecifiedTradeAllowanceCharge>
                      <ram:SpecifiedTradePaymentTerms><ram:DirectDebitMandateID>M-1</ram:DirectDebitMandateID></ram:SpecifiedTradePaymentTerms>
                    </ram:ApplicableHeaderTradeSettlement>
                  </rsm:SupplyChainTradeTransaction>
                </rsm:CrossIndustryInvoice>
                """);

        assertThat(rechnung.art()).isEqualTo("Korrekturrechnung");
        assertThat(rechnung.verkaeufer().steuernummer()).isEqualTo("201/113/40209");
        assertThat(rechnung.lieferort().anschrift()).containsExactly("5020 Salzburg (AT)");
        assertThat(rechnung.positionen().get(0).details()).containsExactly("Rabatt 5 %: -6,00");
        assertThat(rechnung.positionen().get(0).preisBasisMenge()).isEqualByComparingTo("100");
        assertThat(rechnung.zuAbschlaege()).singleElement().satisfies(eintrag -> {
            assertThat(eintrag.zuschlag()).isTrue();
            assertThat(eintrag.grund()).isEqualTo("Fracht");
        });
        assertThat(rechnung.zahlung().art()).isEqualTo("SEPA-Lastschrift");
        assertThat(rechnung.zahlung().mandat()).isEqualTo("M-1");
        assertThat(rechnung.zahlung().glaeubigerId()).isEqualTo("DE98ZZZ09999999999");
    }

    @Test
    @DisplayName("Fremdes Wurzelelement: kein Inhalt; fast leere Rechnung: leere Listen statt Fehler")
    void grenzfaelle() throws Exception {
        assertThat(liesText("<Bestellung><ID>1</ID></Bestellung>")).isNull();
        assertThat(liesText("<Invoice xmlns=\"urn:example:irgendwas\"><ID>1</ID></Invoice>")).isNull();

        ERechnungInhalt leer = liesText(
                "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"/>");
        assertThat(leer.nummer()).isNull();
        assertThat(leer.positionen()).isEmpty();
        assertThat(leer.hinweise()).isEmpty();
        assertThat(leer.lieferort()).isNull();
        assertThat(leer.summen().brutto()).isNull();
    }
}
