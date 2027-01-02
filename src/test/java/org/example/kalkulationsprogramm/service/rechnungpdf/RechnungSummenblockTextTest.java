package org.example.kalkulationsprogramm.service.rechnungpdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.service.RechnungPdfService;
import org.example.kalkulationsprogramm.service.RechnungPdfService.AbrechnungspositionPdfDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.AbrechnungsverlaufPdfDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.AbschlagInfoPdfDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.ContentBlockDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.KopfdatenDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.LayoutDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.RechnungDto;
import org.example.kalkulationsprogramm.service.RechnungPdfService.RectDto;
import org.example.kalkulationsprogramm.service.leistungsdatum.Leistungszeitraum;
import org.example.kalkulationsprogramm.service.steuer.DokumentSteuer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Haelt den gedruckten Text des Summenblocks Zeile fuer Zeile fest: mit Umsatzsteuer genau so, wie
 * er vor dem Kleinunternehmer-Modus (Issue #486) aussah. Nur Dummy-Daten.
 */
class RechnungSummenblockTextTest {

    private static BigDecimal b(String wert) {
        return wert == null ? null : new BigDecimal(wert);
    }

    private static AbrechnungsverlaufPdfDto verlauf(boolean schliesstAb, AbrechnungspositionPdfDto... vorher) {
        return new AbrechnungsverlaufPdfDto("AB-2026-0007", "Auftragsbestätigung", LocalDate.of(2026, 9, 1),
                b("10000"), List.of(vorher), true, null, schliesstAb, null, null);
    }

    private static final AbrechnungspositionPdfDto VORRECHNUNG = new AbrechnungspositionPdfDto("RE-2026-0001",
            "Abschlagsrechnung", LocalDate.of(2026, 9, 15), b("4000"), 1);

    /** Druckt die Rechnung und liefert die Zeilen ab dem Summenblock. */
    private static String summenblock(String typ, String positionNetto, String rabatt,
                                      String abschlagNetto, AbschlagInfoPdfDto info,
                                      AbrechnungsverlaufPdfDto verlauf) throws Exception {
        return summenblock(typ, positionNetto, rabatt, abschlagNetto, info, verlauf, DokumentSteuer.fuer(Steuerart.REGEL));
    }

    private static String ohneSteuer(String typ, String positionNetto, String rabatt, String abschlagNetto,
                                     AbschlagInfoPdfDto info, AbrechnungsverlaufPdfDto verlauf) throws Exception {
        String block = summenblock(typ, positionNetto, rabatt, abschlagNetto, info, verlauf,
                DokumentSteuer.fuer(Steuerart.KLEINUNTERNEHMER));
        assertThat(block).doesNotContainIgnoringCase("Umsatzsteuer", "netto", "brutto", "19 %", "MwSt");
        assertThat(block.lines().toList()).last().isEqualTo("Steuerfrei als Kleinunternehmer nach § 19 UStG.");
        return block;
    }

    private static String summenblock(String typ, String positionNetto, String rabatt,
                                      String abschlagNetto, AbschlagInfoPdfDto info,
                                      AbrechnungsverlaufPdfDto verlauf, DokumentSteuer steuer) throws Exception {
        return summenblock(typ, positionNetto, rabatt, abschlagNetto, info, verlauf, steuer, Skonto.KEINES);
    }

    private static String mitSkonto(String typ, String positionNetto, String abschlagNetto,
                                    AbrechnungsverlaufPdfDto verlauf) throws Exception {
        return summenblock(typ, positionNetto, null, abschlagNetto, null, verlauf, DokumentSteuer.fuer(Steuerart.REGEL),
                new Skonto(b("2"), 10));
    }

    private static String summenblock(String typ, String positionNetto, String rabatt, String abschlagNetto,
                                      AbschlagInfoPdfDto info, AbrechnungsverlaufPdfDto verlauf, DokumentSteuer steuer,
                                      Skonto skonto) throws Exception {
        KopfdatenDto kopf = new KopfdatenDto("RE-2026-0042", LocalDate.of(2026, 10, 12),
                Leistungszeitraum.tag(LocalDate.of(2026, 10, 5)), "Max Mustermann", "Musterweg 7\n54321 Beispielstadt",
                "Badsanierung", "K-1001", typ, null, null, null, null, null, null, skonto, false);
        LayoutDto layout = new LayoutDto(new RectDto(40, 50, 555, 500), new RectDto(40, 50, 555, 780),
                new RectDto(50, 750, 550, 840), new RectDto(50, 20, 550, 100), null);
        List<ContentBlockDto> inhalt = List.of(
                new ContentBlockDto("SERVICE", null, false, 0, "1", "Geländer", null, BigDecimal.ONE, "psch",
                        b(positionNetto), b(positionNetto), false, null, null, null),
                new ContentBlockDto("TEXT", "ENDEMARKE", false, 10, null, null, null, null, null, null, null, false,
                        null, null, null));
        byte[] pdf = new RechnungPdfService().generatePdfBytes(new RechnungDto(layout, kopf, inhalt, null, null,
                null, null, b(rabatt), verlauf, b(abschlagNetto), info, steuer));
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(doc);
            String nachPosition = text.substring(text.indexOf("Geländer") + "Geländer".length());
            String block = nachPosition.substring(nachPosition.indexOf('\n') + 1, nachPosition.indexOf("ENDEMARKE"));
            return block.lines().map(String::strip).filter(z -> !z.isEmpty()).collect(Collectors.joining("\n"));
        }
    }

    @Test
    void rechnungOhneRabatt() throws Exception {
        assertThat(summenblock("Rechnung", "3200", null, null, null, null)).isEqualTo("""
                Nettosumme 3.200,00 €
                Umsatzsteuer 19 % 608,00 €
                Gesamtsumme 3.808,00 €""");
    }

    @Test
    void rechnungMitRabatt() throws Exception {
        assertThat(summenblock("Rechnung", "3200", "10", null, null, null)).isEqualTo("""
                Nettosumme 2.880,00 €
                Rabatt 10,00 % -320,00 €
                Umsatzsteuer 19 % 547,20 €
                Gesamtsumme 3.427,20 €""");
    }

    @Test
    void abschlagOhneBasisdokument() throws Exception {
        assertThat(summenblock("Abschlagsrechnung", "10000", null, "3000",
                new AbschlagInfoPdfDto("prozent", b("30")), null)).isEqualTo("""
                Gesamtauftragssumme (netto) 10.000,00 €
                Abschlagsbetrag (netto) 3.000,00 €
                (ca. 30% der Gesamtsumme)
                Umsatzsteuer 19 % 570,00 €
                Zahlbetrag 3.570,00 €""");
    }

    @Test
    void abschlagMitBruttoEingabe() throws Exception {
        assertThat(summenblock("Abschlagsrechnung", "10000", null, "3000",
                new AbschlagInfoPdfDto("brutto", b("3570")), null)).isEqualTo("""
                Gesamtauftragssumme (netto) 10.000,00 €
                Abschlagsbetrag (netto) 3.000,00 €
                (Eingabe: 3.570,00 € brutto)
                Umsatzsteuer 19 % 570,00 €
                Zahlbetrag 3.570,00 €""");
    }

    @Test
    void abschlagImAbrechnungsstand() throws Exception {
        assertThat(summenblock("Abschlagsrechnung", "10000", "10", "3000",
                new AbschlagInfoPdfDto("brutto", b("3570")), verlauf(false))).isEqualTo("""
                ABRECHNUNGSSTAND
                Mit dieser Rechnung sind 27 % des Auftrags abgerechnet.
                Auftragssumme
                Auftragsbestätigung Nr. AB-2026-0007 vom 01.09.2026
                11.900,00 €
                netto 10.000,00 €
                diese Abschlagsrechnung
                Eingabe: 3.570,00 € brutto
                - 3.213,00 €
                netto 2.700,00 €
                Noch offen 8.687,00 €
                netto 7.300,00 €
                ZU ZAHLEN
                Nettobetrag vor Rabatt 3.000,00 €
                Rabatt 10,00 % - 300,00 €
                Nettobetrag 2.700,00 €
                Umsatzsteuer 19 % 513,00 €
                Zahlbetrag 3.213,00 €""");
    }

    @Test
    void schlussrechnungImAbrechnungsstand() throws Exception {
        assertThat(summenblock("Schlussrechnung", "8000", null, null, null,
                verlauf(true, VORRECHNUNG))).isEqualTo("""
                ABRECHNUNGSSTAND
                Mit dieser Rechnung sind 100 % des Auftrags abgerechnet.
                Auftragssumme
                Auftragsbestätigung Nr. AB-2026-0007 vom 01.09.2026
                11.900,00 €
                netto 10.000,00 €
                1. Abschlagsrechnung Nr. RE-2026-0001
                vom 15.09.2026
                - 4.760,00 €
                netto 4.000,00 €
                diese Schlussrechnung - 4.760,00 €
                netto 4.000,00 €
                Nicht angefallen
                Unterschied zur Auftragsbestätigung
                - 2.380,00 €
                netto 2.000,00 €
                Noch offen 0,00 €
                netto 0,00 €
                ZU ZAHLEN
                Nettobetrag 4.000,00 €
                Umsatzsteuer 19 % 760,00 €
                in den bereits gestellten Rechnungen enthaltene Umsatzsteuer: 760,00 €
                Zahlbetrag 4.760,00 €""");
    }

    // ---- Kleinunternehmer (§ 19 UStG)

    @Test
    void kleinunternehmerRechnungOhneUmsatzsteuer() throws Exception {
        assertThat(ohneSteuer("Rechnung", "3200", null, null, null, null)).isEqualTo("""
                Gesamtsumme 3.200,00 €
                Steuerfrei als Kleinunternehmer nach § 19 UStG.""");
    }

    @Test
    void kleinunternehmerMitRabatt() throws Exception {
        assertThat(ohneSteuer("Rechnung", "3200", "10", null, null, null)).isEqualTo("""
                Zwischensumme 3.200,00 €
                Rabatt 10,00 % -320,00 €
                Gesamtsumme 2.880,00 €
                Steuerfrei als Kleinunternehmer nach § 19 UStG.""");
    }

    @Test
    void kleinunternehmerAbschlag() throws Exception {
        assertThat(ohneSteuer("Abschlagsrechnung", "10000", null, "3000",
                new AbschlagInfoPdfDto("brutto", b("3000")), null)).contains("Abschlagsbetrag 3.000,00 €",
                "Zahlbetrag 3.000,00 €");
    }

    @Test
    void kleinunternehmerAbschlagImAbrechnungsstand() throws Exception {
        assertThat(ohneSteuer("Abschlagsrechnung", "10000", "10", "3000",
                new AbschlagInfoPdfDto("brutto", b("3000")), verlauf(false))).contains("10.000,00 €",
                "Noch offen 7.300,00 €", "Zahlbetrag 2.700,00 €");
    }

    @Test
    void kleinunternehmerSchlussrechnungImAbrechnungsstand() throws Exception {
        assertThat(ohneSteuer("Schlussrechnung", "8000", null, null, null, verlauf(true, VORRECHNUNG)))
                .contains("- 4.000,00 €", "- 2.000,00 €", "Zahlbetrag 4.000,00 €");
    }

    // ---- B1: Bruttoeingabe bei 19 %, danach auf Kleinunternehmer umgestellt

    private static final AbschlagInfoPdfDto EINGABE_1190 = new AbschlagInfoPdfDto("brutto", b("1190"));

    @Test
    void nachDemUmstellenStehtKeineBruttoEingabeMehrDa() throws Exception {
        assertThat(ohneSteuer("Abschlagsrechnung", "10000", null, "1000", EINGABE_1190, null))
                .contains("Zahlbetrag 1.000,00 €").doesNotContain("Eingabe", "1.190");
    }

    @Test
    void nachDemUmstellenZeigtDerAbrechnungsstandDenAnteil() throws Exception {
        assertThat(ohneSteuer("Abschlagsrechnung", "10000", null, "1000", EINGABE_1190, verlauf(false)))
                .contains("ca. 10 % der Auftragssumme", "Zahlbetrag 1.000,00 €").doesNotContain("Eingabe", "1.190");
    }

    // ---- Altbestand: gespeicherter Satz statt 19 %

    @Test
    void gespeicherterAltsatzWirdGedruckt() throws Exception {
        assertThat(summenblock("Rechnung", "3200", null, null, null, null, satz("0.1600"))).isEqualTo("""
                Nettosumme 3.200,00 €
                Umsatzsteuer 16 % 512,00 €
                Gesamtsumme 3.712,00 €""");
        assertThat(summenblock("Rechnung", "1000", null, null, null, null, satz("0.1353")))
                .contains("Umsatzsteuer 13,53 % 135,30 €");
        assertThat(summenblock("Rechnung", "1000", null, null, null, null, satz("0.0000")))
                .contains("Umsatzsteuer 0 % 0,00 €").doesNotContain("Kleinunternehmer");
    }

    @Test
    void abrechnungsstandRechnetMitDemAltsatz() throws Exception {
        assertThat(summenblock("Schlussrechnung", "8000", null, null, null, verlauf(true, VORRECHNUNG),
                satz("0.1600"))).contains("11.600,00 €", "- 4.640,00 €", "Umsatzsteuer 16 % 640,00 €",
                "Zahlbetrag 4.640,00 €").doesNotContain("19 %");
    }

    private static DokumentSteuer satz(String satz) {
        return new DokumentSteuer(Steuerart.REGEL, b(satz));
    }

    @Test
    void skontoUnterDerGesamtsumme() throws Exception {
        assertThat(mitSkonto("Rechnung", "1000", null, null)).isEqualTo("""
                Nettosumme 1.000,00 €
                Umsatzsteuer 19 % 190,00 €
                Gesamtsumme 1.190,00 €
                Bei Zahlung bis 22.10.2026 2 % Skonto (23,80 €): 1.166,20 €""");
    }

    @Test
    void skontoRechnetMitDemZahlbetragDieserRechnung() throws Exception {
        // Abschlag 3.000 € netto = 3.570 € brutto, nicht die ganze Auftragssumme
        assertThat(mitSkonto("Abschlagsrechnung", "10000", "3000", null).lines().toList()).last()
                .isEqualTo("Bei Zahlung bis 22.10.2026 2 % Skonto (71,40 €): 3.498,60 €");
        // Schlussrechnung: 10.000 € − 4.000 € Abschlag = 7.140 € brutto
        assertThat(mitSkonto("Schlussrechnung", "10000", null, verlauf(true, VORRECHNUNG)).lines().toList()).last()
                .isEqualTo("Bei Zahlung bis 22.10.2026 2 % Skonto (142,80 €): 6.997,20 €");
    }

    @ParameterizedTest
    @ValueSource(strings = { "Gutschrift", "Stornorechnung", "1. Mahnung" })
    void andereDokumenteNennenKeinSkonto(String typ) throws Exception {
        assertThat(mitSkonto(typ, "1000", null, null)).doesNotContain("Skonto");
    }

    @Test
    void ohneZahlbetragKeinSkonto() throws Exception {
        assertThat(mitSkonto("Rechnung", "-100", null, null)).doesNotContain("Skonto");
        assertThat(mitSkonto("Rechnung", "0", null, null)).doesNotContain("Skonto");
    }
}
