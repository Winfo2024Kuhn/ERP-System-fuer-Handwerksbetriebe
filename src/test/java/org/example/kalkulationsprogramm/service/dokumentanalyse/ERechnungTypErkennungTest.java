package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Dokumenttyp aus ZUGFeRD-PDF und reiner XML-Rechnung. */
class ERechnungTypErkennungTest extends AnalyseMockBasis {

    @Nested
    class ZugferdDokumentTypErkennung {

        private ZugferdDaten createZugferdDaten(String geschaeftsdokumentart) {
            ZugferdDaten daten = new ZugferdDaten();
            daten.setRechnungsnummer("RE-2025-001");
            daten.setBetrag(new BigDecimal("119.00"));
            daten.setRechnungsdatum(LocalDate.of(2025, 3, 1));
            daten.setGeschaeftsdokumentart(geschaeftsdokumentart);
            return daten;
        }

        @Test
        void setzt_RECHNUNG_typ_bei_zugferd_rechnung() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Rechnung");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.SONSTIG);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "rechnung.pdf", dokument);

            assertThat(result).isNotNull();
            assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            assertThat(result.getDatenquelle()).isEqualTo("ZUGFERD");
            assertThat(result.getVerifiziert()).isTrue();
        }

        @Test
        void setzt_GUTSCHRIFT_typ_bei_zugferd_gutschrift() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Gutschrift");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.SONSTIG);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "gutschrift.pdf", dokument);

            assertThat(result).isNotNull();
            assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
            assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
        }

        @Test
        void setzt_AUFTRAGSBESTAETIGUNG_typ_bei_zugferd() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Auftragsbestätigung");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(null);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "ab_2025.pdf", dokument);

            assertThat(result).isNotNull();
            assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
            assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        }

        @Test
        void setzt_ANGEBOT_typ_bei_zugferd() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Angebot");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.SONSTIG);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "angebot.pdf", dokument);

            assertThat(result).isNotNull();
            assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.ANGEBOT);
            assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.ANGEBOT);
        }

        @Test
        void setzt_LIEFERSCHEIN_typ_bei_zugferd() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Lieferschein");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(null);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "lieferschein.pdf", dokument);

            assertThat(result).isNotNull();
            assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
            assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.LIEFERSCHEIN);
        }

        @Test
        void ueberschreibt_SONSTIG_mit_erkanntem_typ() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Rechnung");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.SONSTIG);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "dokument.pdf", dokument);

            assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        }

        @Test
        void ueberschreibt_nicht_wenn_typ_bereits_gesetzt() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Rechnung");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantDokument dokument = new LieferantDokument();
            dokument.setTyp(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "re.pdf", dokument);

            // Typ bleibt AUFTRAGSBESTAETIGUNG, wird nicht überschrieben
            assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
            // Aber detectedTyp wird gesetzt
            assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        }

        @Test
        void setzt_datenquelle_ZUGFERD() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Rechnung");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "re.pdf", null);

            assertThat(result.getDatenquelle()).isEqualTo("ZUGFERD");
        }

        @Test
        void setzt_verifiziert_true() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Rechnung");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "re.pdf", null);

            assertThat(result.getVerifiziert()).isTrue();
        }

        @Test
        void setzt_confidence_1_0() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Rechnung");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "re.pdf", null);

            assertThat(result.getAiConfidence()).isEqualTo(1.0);
        }

        @Test
        void gibt_null_zurueck_wenn_keine_daten() throws Exception {
            ZugferdDaten daten = new ZugferdDaten(); // Alles null
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "test.pdf", null);

            assertThat(result).isNull();
        }

        @Test
        void uebertraegt_skonto_daten() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Rechnung");
            daten.setSkontoTage(14);
            daten.setSkontoProzent(new BigDecimal("2.0"));
            daten.setNettoTage(30);
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "re.pdf", null);

            assertThat(result.getSkontoTage()).isEqualTo(14);
            assertThat(result.getSkontoProzent()).isEqualByComparingTo(new BigDecimal("2.0"));
            assertThat(result.getNettoTage()).isEqualTo(30);
        }

        @Test
        void uebertraegt_bestellnummer_und_referenz() throws Exception {
            ZugferdDaten daten = createZugferdDaten("Rechnung");
            daten.setBestellnummer("BEST-001");
            daten.setReferenzNummer("AB-2025-042");
            when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(daten);

            LieferantGeschaeftsdokument result = invokeZugferdExtraktion(
                    Path.of("test.pdf"), "re.pdf", null);

            assertThat(result.getBestellnummer()).isEqualTo("BEST-001");
            assertThat(result.getReferenzNummer()).isEqualTo("AB-2025-042");
        }
    }

    @Nested
    class XmlDokumentTypErkennung {

        @Test
        void setzt_RECHNUNG_typ_bei_CrossIndustryInvoice_xml() throws Exception {
            String xmlContent = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rsm:CrossIndustryInvoice>
                    <rsm:ExchangedDocument>
                        <ram:ID>RE-2025-001</ram:ID>
                        <ram:TypeCode>380</ram:TypeCode>
                    </rsm:ExchangedDocument>
                    <rsm:SupplyChainTradeTransaction>
                        <ram:ApplicableHeaderTradeSettlement>
                            <ram:SpecifiedTradeSettlementHeaderMonetarySummation>
                                <ram:GrandTotalAmount>119.00</ram:GrandTotalAmount>
                            </ram:SpecifiedTradeSettlementHeaderMonetarySummation>
                        </ram:ApplicableHeaderTradeSettlement>
                    </rsm:SupplyChainTradeTransaction>
                </rsm:CrossIndustryInvoice>
                """;

            Path tempFile = Files.createTempFile("test_rechnung", ".xml");
            try {
                Files.writeString(tempFile, xmlContent);

                LieferantDokument dokument = new LieferantDokument();
                dokument.setTyp(LieferantDokumentTyp.SONSTIG);

                LieferantGeschaeftsdokument result = invokeXmlExtraktion(tempFile, dokument);

                assertThat(result).isNotNull();
                assertThat(result.getDokumentNummer()).isEqualTo("RE-2025-001");
                assertThat(result.getBetragBrutto()).isEqualByComparingTo(new BigDecimal("119.00"));
                assertThat(result.getDatenquelle()).isEqualTo("XML");
                assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
                assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            } finally {
                Files.deleteIfExists(tempFile);
            }
        }

        @Test
        void setzt_GUTSCHRIFT_bei_TypeCode_381() throws Exception {
            String xmlContent = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rsm:CrossIndustryInvoice>
                    <rsm:ExchangedDocument>
                        <ram:ID>GS-2025-001</ram:ID>
                        <ram:TypeCode>381</ram:TypeCode>
                    </rsm:ExchangedDocument>
                    <rsm:SupplyChainTradeTransaction>
                        <ram:ApplicableHeaderTradeSettlement>
                            <ram:SpecifiedTradeSettlementHeaderMonetarySummation>
                                <ram:GrandTotalAmount>50.00</ram:GrandTotalAmount>
                            </ram:SpecifiedTradeSettlementHeaderMonetarySummation>
                        </ram:ApplicableHeaderTradeSettlement>
                    </rsm:SupplyChainTradeTransaction>
                </rsm:CrossIndustryInvoice>
                """;

            Path tempFile = Files.createTempFile("test_gutschrift", ".xml");
            try {
                Files.writeString(tempFile, xmlContent);

                LieferantDokument dokument = new LieferantDokument();
                dokument.setTyp(null);

                LieferantGeschaeftsdokument result = invokeXmlExtraktion(tempFile, dokument);

                assertThat(result).isNotNull();
                assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
                assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
            } finally {
                Files.deleteIfExists(tempFile);
            }
        }

        @Test
        void setzt_GUTSCHRIFT_bei_CreditNote_tag() throws Exception {
            String xmlContent = """
                <?xml version="1.0" encoding="UTF-8"?>
                <Invoice>
                    <CreditNote>true</CreditNote>
                    <ID>GS-2025-002</ID>
                    <GrandTotalAmount>75.00</GrandTotalAmount>
                </Invoice>
                """;

            Path tempFile = Files.createTempFile("test_credit", ".xml");
            try {
                Files.writeString(tempFile, xmlContent);

                LieferantDokument dokument = new LieferantDokument();
                dokument.setTyp(LieferantDokumentTyp.SONSTIG);

                LieferantGeschaeftsdokument result = invokeXmlExtraktion(tempFile, dokument);

                assertThat(result).isNotNull();
                assertThat(result.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
                assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
            } finally {
                Files.deleteIfExists(tempFile);
            }
        }

        @Test
        void ueberschreibt_SONSTIG_mit_erkanntem_xml_typ() throws Exception {
            String xmlContent = """
                <?xml version="1.0" encoding="UTF-8"?>
                <CrossIndustryInvoice>
                    <ID>RE-2025-099</ID>
                    <PayableAmount>200.00</PayableAmount>
                </CrossIndustryInvoice>
                """;

            Path tempFile = Files.createTempFile("test", ".xml");
            try {
                Files.writeString(tempFile, xmlContent);

                LieferantDokument dokument = new LieferantDokument();
                dokument.setTyp(LieferantDokumentTyp.SONSTIG);

                LieferantGeschaeftsdokument result = invokeXmlExtraktion(tempFile, dokument);

                assertThat(result).isNotNull();
                // SONSTIG wird überschrieben
                assertThat(dokument.getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            } finally {
                Files.deleteIfExists(tempFile);
            }
        }

        @Test
        void gibt_null_bei_nicht_invoice_xml() throws Exception {
            String xmlContent = """
                <?xml version="1.0" encoding="UTF-8"?>
                <ProductCatalog>
                    <Product>
                        <Name>Schraube M8</Name>
                    </Product>
                </ProductCatalog>
                """;

            Path tempFile = Files.createTempFile("test_catalog", ".xml");
            try {
                Files.writeString(tempFile, xmlContent);

                LieferantDokument dokument = new LieferantDokument();

                LieferantGeschaeftsdokument result = invokeXmlExtraktion(tempFile, dokument);

                assertThat(result).isNull();
            } finally {
                Files.deleteIfExists(tempFile);
            }
        }

        @Test
        void setzt_datenquelle_XML() throws Exception {
            String xmlContent = """
                <?xml version="1.0" encoding="UTF-8"?>
                <Invoice>
                    <ID>RE-001</ID>
                    <GrandTotalAmount>100.00</GrandTotalAmount>
                </Invoice>
                """;

            Path tempFile = Files.createTempFile("test", ".xml");
            try {
                Files.writeString(tempFile, xmlContent);

                LieferantGeschaeftsdokument result = invokeXmlExtraktion(tempFile, null);

                assertThat(result).isNotNull();
                assertThat(result.getDatenquelle()).isEqualTo("XML");
                assertThat(result.getAiConfidence()).isEqualTo(1.0);
            } finally {
                Files.deleteIfExists(tempFile);
            }
        }

        @Test
        void parst_datum_im_basic_iso_format() throws Exception {
            String xmlContent = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rsm:CrossIndustryInvoice xmlns:rsm="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100"
                    xmlns:ram="urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100"
                    xmlns:udt="urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100">
                    <rsm:ExchangedDocument>
                        <ram:ID>RE-001</ram:ID>
                        <ram:IssueDateTime><udt:DateTimeString format="102">20250315</udt:DateTimeString></ram:IssueDateTime>
                    </rsm:ExchangedDocument>
                    <ram:GrandTotalAmount>100.00</ram:GrandTotalAmount>
                </rsm:CrossIndustryInvoice>
                """;

            Path tempFile = Files.createTempFile("test", ".xml");
            try {
                Files.writeString(tempFile, xmlContent);

                LieferantGeschaeftsdokument result = invokeXmlExtraktion(tempFile, null);

                assertThat(result).isNotNull();
                assertThat(result.getDokumentDatum()).isEqualTo(LocalDate.of(2025, 3, 15));
            } finally {
                Files.deleteIfExists(tempFile);
            }
        }

        /**
         * Regression: UBL-XRechnung führt Beträge mit currencyID-Attribut
         * (z.B. {@code <cbc:PayableAmount currencyID="EUR">}). Vorher matchte das
         * Regex nur attributlose Tags -> Netto/Brutto blieben leer (0,00 € in den
         * Offenen Posten). Netto, Brutto, MwSt und Fälligkeit müssen extrahiert werden.
         */
        @Test
        void liest_betraege_aus_ubl_xrechnung_mit_currencyId_attribut() throws Exception {
            String xmlContent = """
                <?xml version="1.0" encoding="UTF-8"?>
                <ubl:Invoice xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2" xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2" xmlns:ubl="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2">
                    <cbc:ID>2026-0814</cbc:ID>
                    <cbc:IssueDate>2026-05-29</cbc:IssueDate>
                    <cbc:DueDate>2026-06-12</cbc:DueDate>
                    <cac:TaxTotal>
                        <cbc:TaxAmount currencyID="EUR">138.47</cbc:TaxAmount>
                        <cac:TaxSubtotal>
                            <cbc:TaxableAmount currencyID="EUR">728.80</cbc:TaxableAmount>
                            <cac:TaxCategory>
                                <cbc:Percent>19.00</cbc:Percent>
                            </cac:TaxCategory>
                        </cac:TaxSubtotal>
                    </cac:TaxTotal>
                    <cac:LegalMonetaryTotal>
                        <cbc:TaxExclusiveAmount currencyID="EUR">728.80</cbc:TaxExclusiveAmount>
                        <cbc:TaxInclusiveAmount currencyID="EUR">867.27</cbc:TaxInclusiveAmount>
                        <cbc:PayableAmount currencyID="EUR">867.27</cbc:PayableAmount>
                    </cac:LegalMonetaryTotal>
                </ubl:Invoice>
                """;

            Path tempFile = Files.createTempFile("test_ubl", ".xml");
            try {
                Files.writeString(tempFile, xmlContent);

                LieferantGeschaeftsdokument result = invokeXmlExtraktion(tempFile, null);

                assertThat(result).isNotNull();
                assertThat(result.getDokumentNummer()).isEqualTo("2026-0814");
                assertThat(result.getBetragBrutto()).isEqualByComparingTo(new BigDecimal("867.27"));
                assertThat(result.getBetragNetto()).isEqualByComparingTo(new BigDecimal("728.80"));
                assertThat(result.getMwstSatz()).isEqualByComparingTo(new BigDecimal("0.19"));
                assertThat(result.getDokumentDatum()).isEqualTo(LocalDate.of(2026, 5, 29));
                assertThat(result.getZahlungsziel()).isEqualTo(LocalDate.of(2026, 6, 12));
            } finally {
                Files.deleteIfExists(tempFile);
            }
        }
    }

    private LieferantGeschaeftsdokument invokeZugferdExtraktion(Path dateiPfad, String dateiname,
            LieferantDokument dokument) {
        return mitArt(dokument, kette.eRechnung().versucheZugferdExtraktion(dateiPfad, dateiname, dokument));
    }

    private LieferantGeschaeftsdokument invokeXmlExtraktion(Path dateiPfad, LieferantDokument dokument)
            throws Exception {
        return mitArt(dokument, kette.eRechnung().versucheXmlExtraktion(Files.readString(dateiPfad), dokument));
    }

    /** Wie beim Speichern: Die gelesene Art geht erst nach dem Lesen an das Dokument. */
    private static LieferantGeschaeftsdokument mitArt(LieferantDokument dokument, LieferantGeschaeftsdokument gelesen) {
        if (dokument != null && gelesen != null) {
            BelegArt.legeFest(dokument, gelesen);
        }
        return gelesen;
    }
}
