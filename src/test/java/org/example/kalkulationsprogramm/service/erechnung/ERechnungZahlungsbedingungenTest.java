package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Rechnungsdatum, Fälligkeit, Netto-Tage und Skonto aus nachgebauten E-Rechnungen (Dummy-Daten:
 * Muster Metallhandel GmbH an Max Mustermann).
 */
class ERechnungZahlungsbedingungenTest {

    /** Minimale CII-Rechnung; {@code %s} = Inhalt von ApplicableHeaderTradeSettlement. */
    private static String cii(String datum, String abrechnung) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <rsm:CrossIndustryInvoice xmlns:rsm="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100"
                    xmlns:ram="urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100"
                    xmlns:udt="urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100">
                  <rsm:ExchangedDocument>
                    <ram:ID>MM-2026-0001</ram:ID>
                    <ram:TypeCode>380</ram:TypeCode>
                    <ram:IssueDateTime><udt:DateTimeString format="102">%s</udt:DateTimeString></ram:IssueDateTime>
                  </rsm:ExchangedDocument>
                  <rsm:SupplyChainTradeTransaction>
                    <ram:ApplicableHeaderTradeAgreement>
                      <ram:SellerTradeParty><ram:Name>Muster Metallhandel GmbH</ram:Name></ram:SellerTradeParty>
                      <ram:BuyerTradeParty><ram:Name>Max Mustermann</ram:Name></ram:BuyerTradeParty>
                    </ram:ApplicableHeaderTradeAgreement>
                    <ram:ApplicableHeaderTradeSettlement>
                      <ram:InvoiceCurrencyCode>EUR</ram:InvoiceCurrencyCode>
                      %s
                    </ram:ApplicableHeaderTradeSettlement>
                  </rsm:SupplyChainTradeTransaction>
                </rsm:CrossIndustryInvoice>
                """.formatted(datum, abrechnung);
    }

    private static String ciiBedingung(String beschreibung, String faellig) {
        return "<ram:SpecifiedTradePaymentTerms>"
                + (beschreibung == null ? "" : "<ram:Description>" + beschreibung + "</ram:Description>")
                + (faellig == null ? ""
                        : "<ram:DueDateDateTime><udt:DateTimeString format=\"102\">" + faellig
                                + "</udt:DateTimeString></ram:DueDateDateTime>")
                + "</ram:SpecifiedTradePaymentTerms>";
    }

    /** Minimale UBL-Rechnung; {@code %s} = Elemente nach IssueDate. */
    private static String ubl(String inhalt) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
                    xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2"
                    xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2">
                  <cbc:ID>MM-2026-0002</cbc:ID>
                  <cbc:IssueDate>2026-12-08</cbc:IssueDate>
                  %s
                  <cac:AccountingSupplierParty><cac:Party><cac:PartyName><cbc:Name>Muster Metallhandel GmbH</cbc:Name></cac:PartyName></cac:Party></cac:AccountingSupplierParty>
                </Invoice>
                """.formatted(inhalt);
    }

    private static ERechnungZahlungsbedingungen lies(String xml) {
        return ERechnungZahlungsbedingungen.ausXml(xml).orElseThrow();
    }

    @Test
    @DisplayName("CII ohne Skonto: Datum und Fälligkeit aus den verschachtelten DateTimeStrings, „10 Tage netto“")
    void ciiZehnTageNetto() {
        ERechnungZahlungsbedingungen z = lies(cii("20250526", ciiBedingung("10 Tage netto", "20250605")));

        assertThat(z.rechnungsdatum()).isEqualTo(LocalDate.of(2025, 5, 26));
        assertThat(z.faellig()).isEqualTo(LocalDate.of(2025, 6, 5));
        assertThat(z.nettoTage()).isEqualTo(10);
        assertThat(z.skonto()).isNull();
    }

    @Test
    @DisplayName("CII mit #SKONTO#-Zeile und Freitext: Skonto 14 Tage / 2 %, netto 30, Fälligkeit aus der XML")
    void ciiXRechnungSkonto() {
        String beschreibung = "#SKONTO#TAGE=14#PROZENT=2.00#BASISBETRAG=266.79#\n"
                + "Zahlung innerh. 14 Tage mit 2 % Skonto Zahlung innerh. 30 Tage rein netto";
        ERechnungZahlungsbedingungen z = lies(cii("20261208", ciiBedingung(beschreibung, "20270107")));

        assertThat(z.rechnungsdatum()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(z.faellig()).isEqualTo(LocalDate.of(2027, 1, 7));
        assertThat(z.nettoTage()).isEqualTo(30);
        assertThat(z.skonto()).isEqualTo(new ERechnungSkonto(14, new BigDecimal("2")));
    }

    @Test
    @DisplayName("CII nur Freitext, Fälligkeit = Rechnungsdatum: unplausibel → Rechnungsdatum + 30 Tage")
    void ciiFreitextUnplausibleFaelligkeit() {
        String abrechnung = "<ram:SpecifiedTradeSettlementPaymentMeans><ram:TypeCode>58</ram:TypeCode>"
                + "<ram:Information>  8 Tage/  2% Skonto/ 30 Tage netto</ram:Information>"
                + "</ram:SpecifiedTradeSettlementPaymentMeans>"
                + ciiBedingung("  8 Tage/  2% Skonto/ 30 Tage netto", "20261210");
        ERechnungZahlungsbedingungen z = lies(cii("20261210", abrechnung));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2027, 1, 9));
        assertThat(z.nettoTage()).isEqualTo(30);
        assertThat(z.skonto()).isEqualTo(new ERechnungSkonto(8, new BigDecimal("2")));
    }

    @Test
    @DisplayName("Freitext nur in den Zahlungsmitteln (Information) zählt auch")
    void ciiFreitextNurInZahlungsmitteln() {
        String abrechnung = "<ram:SpecifiedTradeSettlementPaymentMeans>"
                + "<ram:Information>14 Tage 3% Skonto, 30 Tage netto</ram:Information>"
                + "</ram:SpecifiedTradeSettlementPaymentMeans>";
        ERechnungZahlungsbedingungen z = lies(cii("20261201", abrechnung));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(z.nettoTage()).isEqualTo(30);
        assertThat(z.skonto()).isEqualTo(new ERechnungSkonto(14, new BigDecimal("3")));
    }

    @Test
    @DisplayName("Keine Zahlungsbedingungen: nur das Rechnungsdatum")
    void keineBedingungen() {
        ERechnungZahlungsbedingungen z = lies(cii("20261201", ""));

        assertThat(z.rechnungsdatum()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(z.faellig()).isNull();
        assertThat(z.nettoTage()).isNull();
        assertThat(z.skonto()).isNull();
    }

    @Test
    @DisplayName("Nur DueDate ohne Text: Fälligkeit aus der XML, Netto-Tage aus der Differenz")
    void nurDueDate() {
        ERechnungZahlungsbedingungen z = lies(cii("20261201", ciiBedingung(null, "20261215")));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(z.nettoTage()).isEqualTo(14);
    }

    @Test
    @DisplayName("DueDate vor dem Rechnungsdatum ohne Netto-Tage im Text: XML-Wert bleibt, keine Netto-Tage")
    void dueDateVorRechnungsdatum() {
        ERechnungZahlungsbedingungen z = lies(cii("20261201", ciiBedingung(null, "20261120")));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(z.nettoTage()).isNull();
    }

    @Test
    @DisplayName("DueDate vor dem Rechnungsdatum, Text nennt 30 Tage: Rechnungsdatum + 30")
    void dueDateVorRechnungsdatumMitText() {
        ERechnungZahlungsbedingungen z = lies(cii("20261201", ciiBedingung("30 Tage netto", "20261120")));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(z.nettoTage()).isEqualTo(30);
    }

    @Test
    @DisplayName("Mehrere Zahlungsbedingungen mit eigener Fälligkeit: die späteste gilt, nicht die Skonto-Frist")
    void spaetesteFaelligkeit() {
        String abrechnung = ciiBedingung("#SKONTO#TAGE=14#PROZENT=2.00#", "20261215")
                + ciiBedingung("30 Tage netto", "20261231");
        ERechnungZahlungsbedingungen z = lies(cii("20261201", abrechnung));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(z.nettoTage()).isEqualTo(30);
        assertThat(z.skonto()).isEqualTo(new ERechnungSkonto(14, new BigDecimal("2")));
    }

    @Test
    @DisplayName("Fälligkeit vor Rechnungsdatum + Netto-Tage (nur Skonto-Datum in der XML): Rechnungsdatum + Netto-Tage")
    void faelligkeitVorNettoFrist() {
        ERechnungZahlungsbedingungen z = lies(cii("20261201",
                ciiBedingung("14 Tage 2 % Skonto, 30 Tage netto", "20261215")));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(z.nettoTage()).isEqualTo(30);
    }

    @Test
    @DisplayName("Fälligkeit nach Rechnungsdatum + Netto-Tage: der Wert aus der XML bleibt")
    void faelligkeitNachNettoFrist() {
        ERechnungZahlungsbedingungen z = lies(cii("20261201", ciiBedingung("10 Tage netto", "20261220")));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(z.nettoTage()).isEqualTo(10);
    }

    @Test
    @DisplayName("„sofort netto Kasse“ ohne DueDate: fällig am Rechnungsdatum, 0 Netto-Tage")
    void sofortNetto() {
        ERechnungZahlungsbedingungen z = lies(cii("20261201", ciiBedingung("sofort netto Kasse", null)));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(z.nettoTage()).isZero();
    }

    @Test
    @DisplayName("Mehrere Skonto-Stufen (Text und strukturiert): die kürzeste Frist gilt")
    void mehrereStufen() {
        String abrechnung = ciiBedingung("14 Tage 2 % Skonto, 30 Tage netto", "20261231")
                + "<ram:SpecifiedTradePaymentTerms><ram:ApplicableTradePaymentDiscountTerms>"
                + "<ram:BasisPeriodMeasure unitCode=\"DAY\">7</ram:BasisPeriodMeasure>"
                + "<ram:CalculationPercent>3.00</ram:CalculationPercent>"
                + "</ram:ApplicableTradePaymentDiscountTerms></ram:SpecifiedTradePaymentTerms>";
        ERechnungZahlungsbedingungen z = lies(cii("20261201", abrechnung));

        assertThat(z.skonto()).isEqualTo(new ERechnungSkonto(7, new BigDecimal("3")));
        assertThat(z.nettoTage()).isEqualTo(30);
    }

    @Test
    @DisplayName("UBL: IssueDate, DueDate und PaymentTerms/Note mit Freitext-Skonto")
    void ubl() {
        ERechnungZahlungsbedingungen z = lies(ubl("<cbc:DueDate>2027-01-07</cbc:DueDate>"
                + "<cac:PaymentTerms><cbc:Note>14 Tage 2% Skonto, 30 Tage netto</cbc:Note></cac:PaymentTerms>"));

        assertThat(z.rechnungsdatum()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(z.faellig()).isEqualTo(LocalDate.of(2027, 1, 7));
        assertThat(z.nettoTage()).isEqualTo(30);
        assertThat(z.skonto()).isEqualTo(new ERechnungSkonto(14, new BigDecimal("2")));
    }

    @Test
    @DisplayName("UBL: Fälligkeit aus PaymentMeans/PaymentDueDate, Text aus InstructionNote")
    void ublPaymentMeans() {
        ERechnungZahlungsbedingungen z = lies(ubl("<cac:PaymentMeans><cbc:PaymentMeansCode>58</cbc:PaymentMeansCode>"
                + "<cbc:PaymentDueDate>2026-12-18</cbc:PaymentDueDate>"
                + "<cbc:InstructionNote>10 Tage netto</cbc:InstructionNote></cac:PaymentMeans>"));

        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 12, 18));
        assertThat(z.nettoTage()).isEqualTo(10);
        assertThat(z.skonto()).isNull();
    }

    @Test
    @DisplayName("UBL: #SKONTO#-Zeile im Muster der Werkstatt-Rechnung")
    void ublXRechnungSkonto() {
        ERechnungZahlungsbedingungen z = lies(ubl("<cbc:DueDate>2026-12-22</cbc:DueDate>"
                + "<cac:PaymentTerms><cbc:Note>#SKONTO#TAGE=7#PROZENT=2.00#\nZahlbar bis 22.12.2026 ohne Abzug.</cbc:Note>"
                + "</cac:PaymentTerms>"));

        assertThat(z.skonto()).isEqualTo(new ERechnungSkonto(7, new BigDecimal("2")));
        assertThat(z.faellig()).isEqualTo(LocalDate.of(2026, 12, 22));
        assertThat(z.nettoTage()).isEqualTo(14);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "kein xml",
            "<Invoice><ID>'; DROP TABLE lieferant_dokument; --",
            "<Bestellung><IssueDate>2026-12-01</IssueDate></Bestellung>",
            "<!DOCTYPE Invoice [<!ENTITY a \"x\">]><Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"/>",
    })
    @DisplayName("Kaputte XML, unbekanntes Wurzelelement, DOCTYPE: leer, keine Ausnahme")
    void nichtLesbar(String inhalt) {
        assertThat(ERechnungZahlungsbedingungen.ausXml(inhalt)).isEmpty();
    }

    @Test
    @DisplayName("Übergroßer Inhalt wird gar nicht erst gelesen")
    void zuGross() {
        String xml = cii("20261201", "<!--" + "x".repeat((int) AnhangPaarung.MAX_XML_BYTES) + "-->");

        assertThat(ERechnungZahlungsbedingungen.ausXml(xml)).isEmpty();
    }
}
