package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Schnittbilder;
import org.example.kalkulationsprogramm.dto.Bestellung.BestellungResponseDto;
import org.junit.jupiter.api.Test;
import org.example.kalkulationsprogramm.repository.SchnittbilderRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfDesignPruefung;
import org.example.kalkulationsprogramm.service.pdf.PdfFarben;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.example.kalkulationsprogramm.service.pdf.SchnittbildPdfZellen;
import org.mockito.Mockito;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.core.io.ByteArrayResource;

import java.awt.Color;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BestellungPdfServiceTest {

    @Test
    void createsPdfFile() throws Exception {
        BestellungService bestellungService = Mockito.mock(BestellungService.class);
        BestellungResponseDto dto = new BestellungResponseDto();
        dto.setLieferantId(1L);
        dto.setProjektName("Projekt A");
        dto.setExterneArtikelnummer("123");
        dto.setProduktname("Produkt");
        dto.setProdukttext("Text");
        dto.setKommentar("Kommentar");
        dto.setMenge(java.math.BigDecimal.ONE);
        dto.setEinheit("Stk");
        Mockito.when(bestellungService.findeOffeneBestellungen()).thenReturn(List.of(dto));

        BestellungPdfService service = new BestellungPdfService(bestellungService, ohneSchnittbilder(), design(null, null));
        Path pdf = service.generatePdfForLieferant(1L);
        assertTrue(Files.size(pdf) > 0);
        String content = Files.readString(pdf, StandardCharsets.ISO_8859_1);
        assertTrue(content.contains("Bauvorhaben:"));
        assertTrue(content.contains("Rechnungen separat pro Auftrag"));
        Files.deleteIfExists(pdf);
    }

    @Test
    void createsPdfFileForUnknownLieferant() throws Exception {
        BestellungService bestellungService = Mockito.mock(BestellungService.class);
        BestellungResponseDto dto = new BestellungResponseDto();
        dto.setLieferantId(null);
        dto.setProjektName("Projekt B");
        dto.setExterneArtikelnummer("456");
        dto.setProduktname("ProduktB");
        dto.setProdukttext("TextB");
        dto.setKommentar("KommentarB");
        dto.setMenge(java.math.BigDecimal.ONE);
        dto.setEinheit("Stk");
        Mockito.when(bestellungService.findeOffeneBestellungen()).thenReturn(List.of(dto));

        BestellungPdfService service = new BestellungPdfService(bestellungService, ohneSchnittbilder(), design(null, null));
        Path pdf = service.generatePdfForLieferant(null);
        assertTrue(Files.size(pdf) > 0);
        Files.deleteIfExists(pdf);
    }

    @Test
    void createsPdfForProjekt() throws Exception {
        BestellungService bestellungService = Mockito.mock(BestellungService.class);
        BestellungResponseDto dto = new BestellungResponseDto();
        dto.setProjektId(7L);
        dto.setProjektName("Projekt C");
        dto.setRootKategorieId(1);
        dto.setExterneArtikelnummer("789");
        dto.setProduktname("ProdC");
        dto.setProdukttext("TextC");
        dto.setKommentar("KommentarC");
        dto.setMenge(java.math.BigDecimal.ONE);
        dto.setEinheit("Stk");
        Mockito.when(bestellungService.findeOffeneBestellungen()).thenReturn(List.of(dto));

        BestellungPdfService service = new BestellungPdfService(bestellungService, ohneSchnittbilder(), design(null, null));
        Path pdf = service.generatePdfForProjekt(7L);
        assertTrue(Files.size(pdf) > 0);
        Files.deleteIfExists(pdf);
    }

    private static final Color BLAU = new Color(0x1d, 0x4e, 0xd8);

    private static PdfFirmenDesign design(String farbe, org.openpdf.text.Image logo) {
        PdfFirmenDesign design = Mockito.mock(PdfFirmenDesign.class);
        Mockito.when(design.laden()).thenReturn(PdfDesign.aus(farbe, logo, "Musterbetrieb GmbH"));
        return design;
    }

    private static SchnittbildPdfZellen ohneSchnittbilder() {
        return new SchnittbildPdfZellen(Mockito.mock(SchnittbilderRepository.class),
                Mockito.mock(DateiSpeicherService.class));
    }

    private static byte[] bestellungFuerLieferant(PdfFirmenDesign design) throws Exception {
        BestellungService bestellungService = Mockito.mock(BestellungService.class);
        BestellungResponseDto dto = new BestellungResponseDto();
        dto.setLieferantId(1L);
        dto.setProjektName("Projekt A");
        dto.setProduktname("Produkt");
        dto.setMenge(java.math.BigDecimal.ONE);
        dto.setEinheit("Stk");
        BestellungResponseDto zweite = new BestellungResponseDto();
        zweite.setLieferantId(1L);
        zweite.setProjektName("Projekt A");
        zweite.setProduktname("Produkt 2");
        Mockito.when(bestellungService.findeOffeneBestellungen()).thenReturn(List.of(dto, zweite));
        BestellungPdfService service = new BestellungPdfService(bestellungService,
                ohneSchnittbilder(), design);
        Path pdf = service.generatePdfForLieferant(1L);
        try {
            return Files.readAllBytes(pdf);
        } finally {
            Files.deleteIfExists(pdf);
        }
    }

    @Test
    void hinweisAnDenLieferantenIstSaubererTextOhnePluszeichen() throws Exception {
        String text;
        try (PdfReader reader = new PdfReader(bestellungFuerLieferant(design(null, null)))) {
            text = new PdfTextExtractor(reader).getTextFromPage(1).replaceAll("\\s+", " ");
        }

        assertTrue(text.contains("wenn möglich – zusammengefasst werden"), text);
        assertTrue(text.contains("auch bei mehreren Bestellungen. Die benötigten Meter"), text);
        assertFalse(text.contains("+"), text);
    }

    @Test
    void mitFirmenfarbeErscheinenTitelUndTabellenkopfInDieserFarbeMitLogo() throws Exception {
        byte[] pdf = bestellungFuerLieferant(design("#1d4ed8", PdfDesignPruefung.testLogo()));

        assertTrue(PdfDesignPruefung.enthaeltFarbe(pdf, BLAU));
        assertFalse(PdfDesignPruefung.enthaeltFarbe(pdf, new Color(204, 0, 0)), "altes festes Rot");
        assertFalse(PdfDesignPruefung.enthaeltFarbe(pdf, PdfFarben.STANDARD_AKZENT));
        assertTrue(PdfDesignPruefung.enthaeltFarbe(pdf, new Color(245, 245, 245)), "graue Wechselzeile bleibt");
        assertEquals(1, PdfDesignPruefung.anzahlBilder(pdf));
    }

    @Test
    void ohneFirmenfarbeWirdDasBisherigeRotGenutzt() throws Exception {
        byte[] pdf = bestellungFuerLieferant(design(null, null));

        assertTrue(PdfDesignPruefung.enthaeltFarbe(pdf, PdfFarben.STANDARD_AKZENT));
        assertEquals(0, PdfDesignPruefung.anzahlBilder(pdf));
    }

    @Test
    void schnittbildErscheintAlsBildMitFormInBeidenBestellPdfs() throws Exception {
        BestellungService bestellungService = Mockito.mock(BestellungService.class);
        BestellungResponseDto mitBild = zuschnitt("C1");
        BestellungResponseDto ohneBild = zuschnitt("Z9");
        Mockito.when(bestellungService.findeOffeneBestellungen()).thenReturn(List.of(mitBild, ohneBild));
        BestellungPdfService service = new BestellungPdfService(bestellungService,
                new SchnittbildPdfZellen(schnittbilder(), schnittbildDateien()), design(null, null));

        for (Path datei : List.of(service.generatePdfForLieferant(1L), service.generatePdfForProjekt(7L))) {
            byte[] pdf = Files.readAllBytes(datei);
            Files.delete(datei);
            assertEquals(1, PdfDesignPruefung.anzahlBilder(pdf), "nur für C1 ist ein Bild hinterlegt");
            String text = text(pdf);
            assertTrue(text.contains("Form C1"), text);
            assertTrue(text.contains("Form Z9"), text);
        }
    }

    private static BestellungResponseDto zuschnitt(String form) {
        BestellungResponseDto dto = new BestellungResponseDto();
        dto.setLieferantId(1L);
        dto.setProjektId(7L);
        dto.setProjektName("Projekt A");
        dto.setRootKategorieId(1);
        dto.setProduktname("Rohr");
        dto.setSchnittForm(form);
        return dto;
    }

    private static SchnittbilderRepository schnittbilder() {
        Schnittbilder c1 = new Schnittbilder();
        c1.setBildUrlSchnittbild("/api/images/c1.png");
        SchnittbilderRepository repository = Mockito.mock(SchnittbilderRepository.class);
        Mockito.when(repository.findByForm("C1")).thenReturn(c1);
        return repository;
    }

    private static DateiSpeicherService schnittbildDateien() {
        DateiSpeicherService dateien = Mockito.mock(DateiSpeicherService.class);
        Mockito.when(dateien.ladeBildAlsResource("c1.png"))
                .thenReturn(new ByteArrayResource(PdfDesignPruefung.testBild()));
        return dateien;
    }

    private static String text(byte[] pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument doc = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            return new org.apache.pdfbox.text.PDFTextStripper().getText(doc).replaceAll("\\s++", " ");
        }
    }
}
