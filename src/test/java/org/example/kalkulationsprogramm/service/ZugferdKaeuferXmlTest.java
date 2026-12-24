package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.FirmeninformationDto;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdArtikelPosition;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.service.zugferd.ZugferdKaeufer;
import org.example.kalkulationsprogramm.service.zugferd.ZugferdKaeuferErmittlung;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Käuferangaben aus dem Kunden in der erzeugten E-Rechnung: USt-IdNr. als BT-48
 * ({@code SpecifiedTaxRegistration}, schemeID VA) und Leitweg-ID als Käuferreferenz BT-10
 * ({@code BuyerReference}). Fehlen sie, gibt es keine leeren Elemente. Gegengeprüft mit dem
 * Mustang-Validator (EN 16931).
 */
class ZugferdKaeuferXmlTest {

    @TempDir
    Path dir;

    private final FirmeninformationService firmeninformationService = mock(FirmeninformationService.class);
    private final ZugferdKaeuferErmittlung ermittlung = mock(ZugferdKaeuferErmittlung.class);
    private final ZugferdErstellService service = new ZugferdErstellService(firmeninformationService, ermittlung);

    private static FirmeninformationDto musterbetrieb() {
        FirmeninformationDto firma = new FirmeninformationDto();
        firma.setFirmenname("Musterbetrieb GmbH");
        firma.setStrasse("Musterstraße 1");
        firma.setPlz("12345");
        firma.setOrt("Musterstadt");
        firma.setEmail("info@musterbetrieb.example");
        firma.setUstIdNr("DE123456789");
        return firma;
    }

    private static ZugferdDaten rechnung() {
        ZugferdDaten daten = new ZugferdDaten();
        daten.setRechnungsnummer("2026/12/00001");
        daten.setRechnungsdatum(LocalDate.of(2026, 12, 1));
        daten.setLeistungsdatum(LocalDate.of(2026, 11, 20));
        daten.setFaelligkeitsdatum(LocalDate.of(2026, 12, 31));
        daten.setKundenName("Stadt Musterstadt");
        daten.setKundenStrasse("Rathausplatz 1");
        daten.setKundenPlz("54321");
        daten.setKundenOrt("Musterstadt");
        daten.setSteuerart(Steuerart.REGEL);
        daten.setMwstSatz(new BigDecimal("19"));
        daten.getArtikelPositionen().add(new ZugferdArtikelPosition(null, "Geländer montieren", BigDecimal.ONE, "psch",
                new BigDecimal("100.00"), null, null));
        return daten;
    }

    private String[] erzeuge(ZugferdKaeufer kaeufer) throws Exception {
        given(firmeninformationService.getFirmeninformation()).willReturn(musterbetrieb());
        given(ermittlung.fuerDokumentnummer(any())).willReturn(kaeufer);
        Path quelle = dir.resolve("quelle.pdf");
        try (org.apache.pdfbox.pdmodel.PDDocument doc = new org.apache.pdfbox.pdmodel.PDDocument()) {
            org.apache.pdfbox.pdmodel.PDPage seite = new org.apache.pdfbox.pdmodel.PDPage();
            doc.addPage(seite);
            try (org.apache.pdfbox.pdmodel.PDPageContentStream cs =
                    new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, seite)) {
                cs.beginText();
                cs.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Rechnung Stadt Musterstadt");
                cs.endText();
            }
            doc.save(quelle.toFile());
        }
        Path ergebnis = service.erzeuge(quelle.toString(), rechnung());
        try {
            return new String[] {
                    new org.mustangproject.ZUGFeRD.ZUGFeRDImporter(ergebnis.toString()).getUTF8(),
                    new org.mustangproject.validator.ZUGFeRDValidator().validate(ergebnis.toString()) };
        } finally {
            Files.deleteIfExists(ergebnis);
        }
    }

    private static String kaeuferTeil(String xml) {
        return xml.substring(xml.indexOf("<ram:BuyerTradeParty>"), xml.indexOf("</ram:BuyerTradeParty>"));
    }

    @Test
    void leitwegIdWirdKaeuferreferenzUndUstIdNrSteuernummerDesKaeufers() throws Exception {
        String[] ergebnis = erzeuge(new ZugferdKaeufer("DE987654321", "991-33333TEST-33"));
        String xml = ergebnis[0];

        assertThat(xml).contains("<ram:BuyerReference>991-33333TEST-33</ram:BuyerReference>");
        assertThat(kaeuferTeil(xml)).containsPattern(
                "<ram:SpecifiedTaxRegistration>\\s*<ram:ID schemeID=\"VA\">DE987654321</ram:ID>");
        assertThat(ZugferdErstellServiceTest.xmlFehler(ergebnis[1])).isEmpty();
    }

    @Test
    void ohneAngabenKeineLeerenElemente() throws Exception {
        String[] ergebnis = erzeuge(ZugferdKaeufer.KEINE);
        String xml = ergebnis[0];

        assertThat(xml).doesNotContain("<ram:BuyerReference");
        assertThat(kaeuferTeil(xml)).doesNotContain("SpecifiedTaxRegistration");
        assertThat(ZugferdErstellServiceTest.xmlFehler(ergebnis[1])).isEmpty();
    }
}
