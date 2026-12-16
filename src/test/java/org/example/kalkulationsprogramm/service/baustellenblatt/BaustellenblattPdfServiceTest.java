package org.example.kalkulationsprogramm.service.baustellenblatt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfDesignPruefung;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openpdf.text.Image;

import javax.imageio.ImageIO;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Baustellenblatt als PDF: Kopfangaben, Linie, Karo. Dummy-Daten: Max Mustermann. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BaustellenblattPdfServiceTest {

    /** 16.12.2026, 00:30 in Berlin – in UTC noch der 15.12.: das Druckdatum muss Berliner Zeit sein. */
    private static final Clock UHR = Clock.fixed(Instant.parse("2026-12-15T23:30:00Z"), ZoneId.of("Europe/Berlin"));

    @Mock
    private ProjektRepository projektRepository;
    @Mock
    private AnfrageRepository anfrageRepository;
    @Mock
    private PdfFirmenDesign pdfFirmenDesign;

    private BaustellenblattPdfService service;

    @BeforeEach
    void setUp() {
        when(pdfFirmenDesign.laden()).thenReturn(PdfDesign.aus(null, null, "Metallbau Mustermann"));
        service = new BaustellenblattPdfService(projektRepository, anfrageRepository, pdfFirmenDesign, UHR);
    }

    private static Kunde kunde() {
        Kunde kunde = new Kunde();
        kunde.setName("Max Mustermann");
        kunde.setKundennummer("K-1042");
        kunde.setStrasse("Kundenweg 9");
        kunde.setPlz("54321");
        kunde.setOrt("Kundenstadt");
        return kunde;
    }

    private static Projekt projekt() {
        Projekt projekt = new Projekt();
        projekt.setId(5L);
        projekt.setBauvorhaben("Geländer Treppenhaus");
        projekt.setAuftragsnummer("2026-118");
        projekt.setStrasse("Musterstraße 1");
        projekt.setPlz("12345");
        projekt.setOrt("Musterstadt");
        projekt.setKundenId(kunde());
        return projekt;
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(dokument);
        }
    }

    @Test
    void projektBlattEnthaeltAlleKopfangabenAufEinerA4SeiteHoch() throws IOException {
        when(projektRepository.findById(5L)).thenReturn(Optional.of(projekt()));

        BaustellenblattPdf blatt = service.fuerProjekt(5L);

        assertThat(new String(blatt.inhalt(), 0, 5, java.nio.charset.StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        try (PDDocument dokument = Loader.loadPDF(blatt.inhalt())) {
            assertThat(dokument.getNumberOfPages()).isEqualTo(1);
            PDRectangle seite = dokument.getPage(0).getMediaBox();
            assertThat(seite.getWidth()).isCloseTo(PDRectangle.A4.getWidth(), within(1f));
            assertThat(seite.getHeight()).isCloseTo(PDRectangle.A4.getHeight(), within(1f));
        }
        assertThat(text(blatt.inhalt())).contains(
                "Baustellenblatt", "Projekt", "Geländer Treppenhaus", "Auftragsnummer", "2026-118",
                "Kunde", "Max Mustermann", "Adresse", "Musterstraße 1, 12345 Musterstadt",
                "Kundennummer", "K-1042", "Druckdatum", "16.12.2026", "Skizzen & Notizen");
        assertThat(blatt.dateiname()).isEqualTo("Baustellenblatt_2026-118.pdf");
    }

    @Test
    void leereWerteStehenAlsStrichImBlatt() throws IOException {
        Projekt leer = new Projekt();
        leer.setId(9L);
        when(projektRepository.findById(9L)).thenReturn(Optional.of(leer));

        BaustellenblattPdf blatt = service.fuerProjekt(9L);

        String text = text(blatt.inhalt());
        assertThat(text).contains("Projekt", "Kunde", "Adresse", "Kundennummer", "–");
        assertThat(text.chars().filter(c -> c == '–').count()).isGreaterThanOrEqualTo(5);
        assertThat(blatt.dateiname()).isEqualTo("Baustellenblatt_9.pdf");
    }

    @Test
    void dateinameEnthaeltNurSichereZeichen() {
        Projekt projekt = projekt();
        projekt.setAuftragsnummer("2026/07/00001 \"x\"");
        when(projektRepository.findById(5L)).thenReturn(Optional.of(projekt));

        assertThat(service.fuerProjekt(5L).dateiname()).isEqualTo("Baustellenblatt_2026_07_00001__x_.pdf");
    }

    @Test
    void anfrageBlattZeigtAnfrageNummer() throws IOException {
        Anfrage anfrage = new Anfrage();
        anfrage.setId(77L);
        anfrage.setBauvorhaben("Vordach Hauseingang");
        anfrage.setKunde(kunde());
        when(anfrageRepository.findById(77L)).thenReturn(Optional.of(anfrage));

        BaustellenblattPdf blatt = service.fuerAnfrage(77L);

        assertThat(text(blatt.inhalt())).contains("Anfrage", "Nr. 77", "Vordach Hauseingang",
                "Kundenweg 9, 54321 Kundenstadt", "16.12.2026");
        assertThat(blatt.dateiname()).isEqualTo("Baustellenblatt_Anfrage_77.pdf");
    }

    @Test
    void unbekanntesProjektUndUnbekannteAnfrageGeben404() {
        when(projektRepository.findById(404L)).thenReturn(Optional.empty());
        when(anfrageRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.fuerProjekt(404L))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Projekt nicht gefunden.");
                });
        assertThatThrownBy(() -> service.fuerAnfrage(404L))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getReason()).isEqualTo("Anfrage nicht gefunden.");
                });
    }

    @Test
    void linieInFirmenfarbeUndKaroInHellgrau() throws IOException {
        PdfDesign blau = PdfDesign.aus("#1d4ed8", null, "Metallbau Mustermann");
        when(pdfFirmenDesign.laden()).thenReturn(blau);
        when(projektRepository.findById(5L)).thenReturn(Optional.of(projekt()));

        byte[] pdf = service.fuerProjekt(5L).inhalt();

        assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, blau.akzent())).isTrue();
        assertThat(PdfDesignPruefung.enthaeltFarbe(pdf, BaustellenblattLayout.KARO_FARBE)).isTrue();
        assertThat(PdfDesignPruefung.anzahlBilder(pdf)).isZero();
    }

    @Test
    void xssUndSqlTexteWerdenWoertlichGedruckt() throws IOException {
        Projekt projekt = projekt();
        projekt.setBauvorhaben("<script>alert(1)</script>");
        projekt.setAuftragsnummer("'; DROP TABLE projekt; --");
        when(projektRepository.findById(5L)).thenReturn(Optional.of(projekt));

        BaustellenblattPdf blatt = service.fuerProjekt(5L);

        assertThat(text(blatt.inhalt())).contains("<script>alert(1)</script>", "'; DROP TABLE projekt; --");
        assertThat(blatt.dateiname()).matches("Baustellenblatt_[A-Za-z0-9_-]++\\.pdf");
    }

    /** Dummy-Firmenlogo mit ungewöhnlicher Größe (37 × 23 px), damit genau dieses Bild wiedererkannt wird. */
    private static Image dummyLogo() throws IOException {
        BufferedImage bild = new BufferedImage(37, 23, BufferedImage.TYPE_INT_RGB);
        bild.setRGB(0, 0, 0xBE123C);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(bild, "png", out);
        return Image.getInstance(out.toByteArray());
    }

    /** Größen (Breite × Höhe in Pixeln) aller Bilder auf Seite 1. */
    private static List<String> bildGroessen(byte[] pdf) throws IOException {
        List<String> groessen = new ArrayList<>();
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            PDResources ressourcen = dokument.getPage(0).getResources();
            for (COSName name : ressourcen.getXObjectNames()) {
                if (ressourcen.getXObject(name) instanceof PDImageXObject bild) {
                    groessen.add(bild.getWidth() + "x" + bild.getHeight());
                }
            }
        }
        return groessen;
    }

    @Test
    void firmenlogoStehtAufJedemBlattFuerProjektUndAnfrage() throws IOException {
        when(pdfFirmenDesign.laden()).thenReturn(PdfDesign.aus(null, dummyLogo(), "Metallbau Mustermann"));
        when(projektRepository.findById(5L)).thenReturn(Optional.of(projekt()));
        Anfrage anfrage = new Anfrage();
        anfrage.setId(77L);
        anfrage.setKunde(kunde());
        when(anfrageRepository.findById(77L)).thenReturn(Optional.of(anfrage));

        for (byte[] pdf : List.of(service.fuerProjekt(5L).inhalt(), service.fuerAnfrage(77L).inhalt())) {
            assertThat(PdfDesignPruefung.anzahlBilder(pdf)).isEqualTo(1);
            assertThat(bildGroessen(pdf)).containsExactly("37x23");
        }
    }

    @Test
    void ohneHinterlegtesLogoEntstehtDasBlattOhneErsatzlogo() throws IOException {
        when(projektRepository.findById(5L)).thenReturn(Optional.of(projekt()));
        Anfrage anfrage = new Anfrage();
        anfrage.setId(77L);
        when(anfrageRepository.findById(77L)).thenReturn(Optional.of(anfrage));

        for (byte[] pdf : List.of(service.fuerProjekt(5L).inhalt(), service.fuerAnfrage(77L).inhalt())) {
            assertThat(text(pdf)).contains("Baustellenblatt");
            assertThat(PdfDesignPruefung.anzahlBilder(pdf)).isZero();
        }
    }
}
