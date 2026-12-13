package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ERechnungSkontoTest {

    private static final String CII_BEDINGUNG =
            "<ram:Description>Zahlbar innerhalb von 14 Tagen ohne Abzug.</ram:Description>";

    private static String muster(String datei) throws Exception {
        return Files.readString(Path.of("src/test/resources/erechnung", datei));
    }

    /** Skonto über den einzigen Einstieg für Geschäftsdaten, {@link ERechnungZahlungsbedingungen}. */
    private static java.util.Optional<ERechnungSkonto> skonto(String xml) {
        return ERechnungZahlungsbedingungen.ausXml(xml).map(ERechnungZahlungsbedingungen::skonto);
    }

    private static String ciiMit(String bedingungen) throws Exception {
        return muster("xrechnung-cii.xml").replace(CII_BEDINGUNG, bedingungen);
    }

    @Test
    @DisplayName("UBL: #SKONTO#-Zeile in PaymentTerms/Note")
    void ubl() throws Exception {
        assertThat(skonto(muster("xrechnung-ubl-werkstatt.xml")))
                .contains(new ERechnungSkonto(7, new BigDecimal("2")));
    }

    @Test
    @DisplayName("CII: #SKONTO#-Zeile in der Beschreibung, mit Leerzeichen und Basisbetrag")
    void ciiBeschreibung() throws Exception {
        assertThat(skonto(ciiMit(
                "<ram:Description>#SKONTO#TAGE=10#PROZENT=2.50#BASISBETRAG=357.00#</ram:Description>")))
                .contains(new ERechnungSkonto(10, new BigDecimal("2.5")));
    }

    @Test
    @DisplayName("CII: strukturierte Angabe; nur ganze Tage, nur Einheit DAY")
    void ciiStrukturiert() throws Exception {
        String vorlage = CII_BEDINGUNG + "<ram:ApplicableTradePaymentDiscountTerms>"
                + "<ram:BasisPeriodMeasure unitCode=\"%s\">%s</ram:BasisPeriodMeasure>"
                + "<ram:CalculationPercent>%s</ram:CalculationPercent></ram:ApplicableTradePaymentDiscountTerms>";

        assertThat(skonto(ciiMit(vorlage.formatted("DAY", "8", "3.00"))))
                .contains(new ERechnungSkonto(8, new BigDecimal("3")));
        assertThat(skonto(ciiMit(vorlage.formatted("MON", "1", "3.00")))).isEmpty();
        assertThat(skonto(ciiMit(vorlage.formatted("DAY", "7.5", "3.00")))).isEmpty();
        assertThat(skonto(ciiMit(vorlage.formatted("DAY", "0", "3.00")))).isEmpty();
        assertThat(skonto(ciiMit(vorlage.formatted("DAY", "8", "0")))).isEmpty();
        assertThat(skonto(ciiMit(vorlage.formatted("DAY", "99999999999", "3")))).isEmpty();
    }

    @Test
    @DisplayName("Mehrere Stufen: die mit der kürzesten Frist")
    void mehrereStufen() throws Exception {
        assertThat(skonto(ciiMit(
                "<ram:Description>#SKONTO#TAGE=14#PROZENT=2.00#\n#SKONTO#TAGE=7#PROZENT=3.00#</ram:Description>")))
                .contains(new ERechnungSkonto(7, new BigDecimal("3")));
    }

    @Test
    @DisplayName("0 Tage oder 0 Prozent, Verzugszinsen oder gar keine Angabe: kein Skonto")
    void keinSkonto() throws Exception {
        assertThat(skonto(muster("xrechnung-ubl.xml"))).isEmpty();
        assertThat(skonto(muster("xrechnung-cii.xml"))).isEmpty();
        assertThat(skonto(muster("xrechnung-ubl-werkstatt.xml")
                .replace("#SKONTO#TAGE=7#PROZENT=2.00#", "#SKONTO#TAGE=0#PROZENT=0.00#"))).isEmpty();
        assertThat(skonto(muster("xrechnung-ubl-werkstatt.xml")
                .replace("#SKONTO#TAGE=7#PROZENT=2.00#", "#VERZUG#TAGE=30#PROZENT=9.00#"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "kein xml",
            "<Bestellung><Note>#SKONTO#TAGE=7#PROZENT=2.00#</Note></Bestellung>",
            "<!DOCTYPE Invoice [<!ENTITY a \"#SKONTO#TAGE=7#PROZENT=2.00#\">]><Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"/>",
            "<Invoice><ID>'; DROP TABLE lieferant_dokument; --</ID>" })
    @DisplayName("Keine lesbare E-Rechnung: kein Skonto, keine Ausnahme")
    void keineERechnung(String inhalt) {
        assertThat(skonto(inhalt)).isEmpty();
        assertThat(skonto(null)).isEmpty();
    }

    @Test
    @DisplayName("Freitext-Skonto in der Beschreibung zählt für die Geschäftsdaten")
    void freitext() throws Exception {
        assertThat(skonto(ciiMit("<ram:Description>8 Tage 2 % Skonto, 30 Tage netto</ram:Description>")))
                .contains(new ERechnungSkonto(8, new BigDecimal("2")));
    }

    @Test
    @DisplayName("Lesefassung: strukturiertes CII-Skonto steht als Satz bei den Zahlungsbedingungen, nicht doppelt")
    void lesefassungNenntStrukturiertesSkonto() throws Exception {
        String xml = ciiMit("<ram:Description>#SKONTO#TAGE=8#PROZENT=3.00#</ram:Description>"
                + "<ram:ApplicableTradePaymentDiscountTerms>"
                + "<ram:BasisPeriodMeasure unitCode=\"DAY\">8</ram:BasisPeriodMeasure>"
                + "<ram:CalculationPercent>3.00</ram:CalculationPercent></ram:ApplicableTradePaymentDiscountTerms>");

        ERechnungInhalt rechnung = ERechnungLeser.lies(
                org.example.kalkulationsprogramm.util.SicheresXml.parse(xml).getDocumentElement());

        assertThat(rechnung.zahlung().bedingungen())
                .containsExactly("3 % Skonto bei Zahlung innerhalb von 8 Tagen");
    }

    @Test
    @DisplayName("Übergroßer Inhalt wird gar nicht erst gelesen")
    void zuGross() throws Exception {
        String xml = muster("xrechnung-ubl-werkstatt.xml");
        String aufgeblaeht = xml.replace("</Invoice>",
                "<!--" + "x".repeat((int) AnhangPaarung.MAX_XML_BYTES) + "--></Invoice>");

        assertThat(skonto(aufgeblaeht)).isEmpty();
    }
}
