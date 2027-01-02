package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentAnalyseTestAufbau.mitDaten;
import static org.example.kalkulationsprogramm.service.dokumentanalyse.DokumentAnalyseTestAufbau.musterXml;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.AnalyzeResponse;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** E-Rechnung (ZUGFeRD-PDF und reine XML) lesen: Speichern und Vorschau mit ihren heutigen Unterschieden. */
class ERechnungDatenLeserTest {

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau analyse;

    @BeforeEach
    void setUp() {
        analyse = new DokumentAnalyseTestAufbau(ablage);
    }

    @Nested
    @DisplayName("ZUGFeRD")
    class Zugferd {

        private ZugferdDaten zugferd(String art) {
            ZugferdDaten daten = new ZugferdDaten();
            daten.setRechnungsnummer("RE-2026-0001");
            daten.setRechnungsdatum(LocalDate.of(2026, 3, 5));
            daten.setFaelligkeitsdatum(LocalDate.of(2026, 4, 4));
            daten.setBetrag(new BigDecimal("119.00"));
            daten.setBetragNetto(new BigDecimal("100.00"));
            daten.setMwstSatz(new BigDecimal("0.19"));
            daten.setBestellnummer("B-1");
            daten.setReferenzNummer("AB-1");
            daten.setSkontoTage(8);
            daten.setSkontoProzent(new BigDecimal("2"));
            daten.setNettoTage(30);
            daten.setBereitsGezahlt(true);
            daten.setGeschaeftsdokumentart(art);
            return daten;
        }

        private void zugferdEnthaelt(ZugferdDaten daten) {
            when(analyse.zugferd.extract(any(), any())).thenReturn(daten);
        }

        @ParameterizedTest(name = "{0} → Vorschau {1}, Speichern {2}")
        @CsvSource(nullValues = "-", value = {
                "Rechnung, RECHNUNG, RECHNUNG",
                "Angebot, ANGEBOT, ANGEBOT",
                "Auftragsbestätigung, AUFTRAGSBESTAETIGUNG, AUFTRAGSBESTAETIGUNG",
                "Gutschrift, GUTSCHRIFT, GUTSCHRIFT",
                "Lieferschein, RECHNUNG, LIEFERSCHEIN",
                "Lieferavis, RECHNUNG, -",
                "-, RECHNUNG, -" })
        @DisplayName("Belegart: einen Lieferschein kennt nur das Speichern")
        void belegart(String art, LieferantDokumentTyp inVorschau, LieferantDokumentTyp beimSpeichern)
                throws Exception {
            zugferdEnthaelt(zugferd(art));
            Path pdf = analyse.pdf("beleg.pdf", 1);

            assertThat(analyse.vorschau(pdf, "beleg.pdf").getDokumentTyp()).isEqualTo(inVorschau);
            assertThat(analyse.liesOhneSpeichern(pdf, "beleg.pdf").getDetectedTyp()).isEqualTo(beimSpeichern);
            assertThat(analyse.kiAufrufe).isEmpty();
        }

        @Test
        @DisplayName("Vorschau übernimmt alle Kopfdaten")
        void vorschau() throws Exception {
            zugferdEnthaelt(zugferd("Rechnung"));

            AnalyzeResponse vorschau = analyse.vorschau(analyse.pdf("beleg.pdf", 1), "Beleg.PDF");

            assertThat(vorschau.getDokumentNummer()).isEqualTo("RE-2026-0001");
            assertThat(vorschau.getDokumentDatum()).isEqualTo(LocalDate.of(2026, 3, 5));
            assertThat(vorschau.getZahlungsziel()).isEqualTo(LocalDate.of(2026, 4, 4));
            assertThat(vorschau.getBetragBrutto()).isEqualByComparingTo("119.00");
            assertThat(vorschau.getBetragNetto()).isEqualByComparingTo("100.00");
            assertThat(vorschau.getMwstSatz()).isEqualByComparingTo("0.19");
            assertThat(vorschau.getBestellnummer()).isEqualTo("B-1");
            assertThat(vorschau.getReferenzNummer()).isEqualTo("AB-1");
            assertThat(vorschau.getSkontoTage()).isEqualTo(8);
            assertThat(vorschau.getSkontoProzent()).isEqualByComparingTo("2");
            assertThat(vorschau.getNettoTage()).isEqualTo(30);
            assertThat(vorschau.getBereitsGezahlt()).isTrue();
            assertThat(vorschau.getAiConfidence()).isEqualTo(1.0);
            assertThat(vorschau.getAnalyseQuelle()).isEqualTo("ZUGFeRD");
        }

        @Test
        @DisplayName("Schon bezahlt: das Rechnungsdatum gilt als Zahldatum")
        void schonBezahlt() throws Exception {
            zugferdEnthaelt(zugferd("Rechnung"));

            LieferantGeschaeftsdokument daten = analyse.liesOhneSpeichern(analyse.pdf("beleg.pdf", 1), "beleg.pdf");

            assertThat(daten.getBezahlt()).isTrue();
            assertThat(daten.getBereitsGezahlt()).isTrue();
            assertThat(daten.getBezahltAm()).isEqualTo(LocalDate.of(2026, 3, 5));
            assertThat(daten.getZahlungsziel()).isEqualTo(LocalDate.of(2026, 4, 4));
        }

        @Test
        @DisplayName("Erneut auslesen: Nummer, Datum und Brutto werden immer überschrieben, der Rest nur mit Wert")
        void erneutAuslesen() throws Exception {
            LieferantDokument beleg = analyse.belegMitPdf(20L, LieferantDokumentTyp.RECHNUNG);
            LieferantGeschaeftsdokument vorhanden = mitDaten(beleg, "ALT-1", "AI");
            vorhanden.setDokumentDatum(LocalDate.of(2025, 1, 1));
            vorhanden.setBetragNetto(new BigDecimal("50.00"));
            vorhanden.setSkontoTage(14);
            ZugferdDaten nurBetrag = new ZugferdDaten();
            nurBetrag.setBetrag(new BigDecimal("119.00"));
            zugferdEnthaelt(nurBetrag);

            LieferantGeschaeftsdokument daten = analyse.analysiere(beleg);

            assertThat(daten).isSameAs(vorhanden);
            assertThat(daten.getDokumentNummer()).isNull();
            assertThat(daten.getDokumentDatum()).isNull();
            assertThat(daten.getBetragBrutto()).isEqualByComparingTo("119.00");
            assertThat(daten.getBetragNetto()).isEqualByComparingTo("50.00");
            assertThat(daten.getSkontoTage()).isEqualTo(14);
            assertThat(daten.getDatenquelle()).isEqualTo("ZUGFERD");
        }

        @Test
        @DisplayName("Keine oder nicht lesbare ZUGFeRD-Daten: die KI liest die PDF")
        void rueckfallAufKi() throws Exception {
            Path pdf = analyse.pdf("beleg.pdf", 1);
            String ki = "{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-1\"}";
            when(analyse.zugferd.extract(any(), any())).thenThrow(new IllegalStateException("nicht lesbar"));
            analyse.kiAntwortet(ki, ki);

            assertThat(analyse.vorschau(pdf, "beleg.pdf").getAnalyseQuelle()).isEqualTo("KI");
            assertThat(analyse.liesOhneSpeichern(pdf, "beleg.pdf").getDokumentNummer()).isEqualTo("LS-1");
        }
    }

    @Nested
    @DisplayName("Reine XML")
    class ReineXml {

        private static final String BRUTTO_ZEILE =
                "<cbc:PayableAmount currencyID=\"EUR\">357.00</cbc:PayableAmount>";

        private Path xml(String inhalt) throws Exception {
            return analyse.datei("rechnung.xml", inhalt);
        }

        private AnalyzeResponse vorschau(String inhalt) throws Exception {
            return analyse.vorschau(xml(inhalt), "rechnung.xml");
        }

        private LieferantGeschaeftsdokument speichern(String inhalt) throws Exception {
            return analyse.liesOhneSpeichern(xml(inhalt), "rechnung.xml");
        }

        @Test
        @DisplayName("Netto und MwSt-Satz liest nur das Speichern")
        void nettoNurBeimSpeichern() throws Exception {
            String xml = musterXml("xrechnung-ubl.xml");

            AnalyzeResponse vorschau = vorschau(xml);
            assertThat(vorschau.getBetragBrutto()).isEqualByComparingTo("357.00");
            assertThat(vorschau.getBetragNetto()).isNull();
            assertThat(vorschau.getMwstSatz()).isNull();
            assertThat(vorschau.getBereitsGezahlt()).isNull();
            assertThat(vorschau.getAiConfidence()).isEqualTo(1.0);

            LieferantGeschaeftsdokument daten = speichern(xml);
            assertThat(daten.getBetragNetto()).isEqualByComparingTo("300.00");
            assertThat(daten.getMwstSatz()).isEqualByComparingTo("0.19");
            assertThat(daten.getVerifiziert()).isTrue();
            assertThat(daten.getAiConfidence()).isEqualTo(1.0);
        }

        @Test
        @DisplayName("Brutto nur als TaxInclusiveAmount: die Vorschau kennt dieses Feld nicht")
        void bruttoNurAlsTaxInclusiveAmount() throws Exception {
            String xml = musterXml("xrechnung-ubl.xml").replace(BRUTTO_ZEILE, "");

            assertThat(vorschau(xml).getBetragBrutto()).isNull();
            assertThat(vorschau(xml).getDokumentNummer()).isEqualTo("RE-2026-0915");
            assertThat(speichern(xml).getBetragBrutto()).isEqualByComparingTo("357.00");
        }

        @Test
        @DisplayName("Angezahlte Rechnung: als Brutto zählt heute der noch zu zahlende Betrag")
        void angezahlt() throws Exception {
            String xml = musterXml("xrechnung-ubl.xml").replace(BRUTTO_ZEILE, BRUTTO_ZEILE.replace("357", "157"));

            assertThat(vorschau(xml).getBetragBrutto()).isEqualByComparingTo("157.00");
            assertThat(speichern(xml).getBetragBrutto()).isEqualByComparingTo("157.00");
        }

        @Test
        @DisplayName("Betrag in der XML nicht lesbar: er bleibt leer, die Nummer wird trotzdem gelesen")
        void betragNichtLesbar() throws Exception {
            String xml = musterXml("xrechnung-ubl.xml").replace(BRUTTO_ZEILE, BRUTTO_ZEILE.replace("357.00", "offen"));

            assertThat(vorschau(xml).getBetragBrutto()).isNull();
            assertThat(vorschau(xml).getDokumentNummer()).isEqualTo("RE-2026-0915");
            assertThat(speichern(xml).getBetragBrutto()).isNull();
            assertThat(speichern(xml).getDokumentNummer()).isEqualTo("RE-2026-0915");
        }

        @Test
        @DisplayName("Fehlt das Netto, rechnet das Speichern es aus Brutto und Satz")
        void nettoAusBrutto() throws Exception {
            String xml = musterXml("xrechnung-ubl.xml")
                    .replace("<cbc:TaxExclusiveAmount currencyID=\"EUR\">300.00</cbc:TaxExclusiveAmount>", "");

            assertThat(speichern(xml).getBetragNetto()).isEqualByComparingTo("300.00");
        }

        @Test
        @DisplayName("Gutschrift (TypeCode 381): die Vorschau zeigt trotzdem Rechnung")
        void gutschrift() throws Exception {
            String xml = musterXml("xrechnung-cii.xml")
                    .replace("<ram:TypeCode>380</ram:TypeCode>", "<ram:TypeCode>381</ram:TypeCode>");

            assertThat(vorschau(xml).getDokumentTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            LieferantGeschaeftsdokument daten = speichern(xml);
            assertThat(daten.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
            assertThat(daten.getPreisTyp()).isEqualTo(LieferantDokumentTyp.GUTSCHRIFT);
        }

        @Test
        @DisplayName("Preistyp: nur CII nennt ihn, den InvoiceTypeCode von UBL liest das Programm nicht")
        void preisTyp() throws Exception {
            assertThat(speichern(musterXml("xrechnung-cii.xml")).getPreisTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            LieferantGeschaeftsdokument ubl = speichern(musterXml("xrechnung-ubl.xml"));
            assertThat(ubl.getPreisTyp()).isNull();
            assertThat(ubl.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        }

        @Test
        @DisplayName("Zeichensatz aus der XML-Deklaration (ISO-8859-1)")
        void zeichensatz() throws Exception {
            String xml = musterXml("xrechnung-ubl.xml").replace("UTF-8", "ISO-8859-1")
                    .replace("RE-2026-0915", "RE-Ü-0915");
            Path datei = analyse.datei("rechnung.xml", xml.getBytes(StandardCharsets.ISO_8859_1));

            assertThat(analyse.vorschau(datei, "rechnung.xml").getDokumentNummer()).isEqualTo("RE-Ü-0915");
            assertThat(analyse.liesOhneSpeichern(datei, "rechnung.xml").getDokumentNummer()).isEqualTo("RE-Ü-0915");
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({
                "keine Rechnung,            <Bestellung><ID>4711</ID></Bestellung>",
                "Rechnung ohne jede Angabe, <Invoice><Name>Muster</Name></Invoice>",
                "reine UBL-Gutschrift,      <CreditNote><ID>GS-1</ID></CreditNote>" })
        @DisplayName("Nicht verwertbare XML geht an die KI – Dateityp XML nur beim Lesen ohne Speichern")
        void rueckfallAufKi(String fall, String inhalt) throws Exception {
            String ki = "{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-1\"}";
            analyse.kiAntwortet(ki, ki, ki);
            LieferantDokument beleg = analyse.beleg(21L, null, "rechnung.xml");

            assertThat(speichern(inhalt).getDokumentNummer()).isEqualTo("LS-1");
            assertThat(vorschau(inhalt).getAnalyseQuelle()).isEqualTo("KI");
            assertThat(analyse.analysiere(beleg).getDokumentNummer()).isEqualTo("LS-1");

            assertThat(analyse.kiAufrufe).extracting(DokumentAnalyseTestAufbau.KiAufruf::mimeType)
                    .containsExactly("application/xml", "application/pdf", "application/pdf");
        }
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({ "scan.pdf, application/pdf", "Foto.JPG, image/jpeg", "foto.jpeg, image/jpeg", "foto.png, image/png",
            "foto.heic, application/pdf" })
    @DisplayName("Dateityp für die KI kommt auf allen drei Wegen aus der Endung, unbekannt gilt als PDF")
    void dateityp(String name, String erwartet) throws Exception {
        String ki = "{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-1\"}";
        analyse.kiAntwortet(ki, ki, ki);
        Path datei = analyse.datei(name, new byte[] { 1 });
        LieferantDokument beleg = analyse.beleg(22L, null, name);

        analyse.liesOhneSpeichern(datei, name);
        analyse.vorschau(datei, name);
        analyse.analysiere(beleg);

        assertThat(analyse.kiAufrufe).extracting(DokumentAnalyseTestAufbau.KiAufruf::mimeType)
                .containsExactly(erwartet, erwartet, erwartet);
    }

    @Test
    @DisplayName("Ohne Dateinamen: Lesen ohne Speichern nimmt PDF an, die Vorschau ergibt nichts")
    void ohneDateinamen() throws Exception {
        Path datei = analyse.datei("ohne-namen", new byte[] { 1 });
        analyse.kiAntwortet("{\"dokumentTyp\":\"LIEFERSCHEIN\",\"dokumentNummer\":\"LS-1\"}");

        assertThat(analyse.liesOhneSpeichern(datei, null).getDokumentNummer()).isEqualTo("LS-1");
        assertThat(analyse.vorschau(datei, null)).isNull();
        assertThat(analyse.vorschauMehrere(datei, null)).isEmpty();

        assertThat(analyse.kiAufrufe).singleElement()
                .satisfies(aufruf -> assertThat(aufruf.mimeType()).isEqualTo("application/pdf"));
    }
}
