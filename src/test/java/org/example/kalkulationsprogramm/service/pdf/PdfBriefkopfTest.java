package org.example.kalkulationsprogramm.service.pdf;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.util.PdfWriterFabrik;
import org.junit.jupiter.api.Test;
import org.openpdf.text.Document;
import org.openpdf.text.Image;
import org.openpdf.text.Paragraph;

import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Gemeinsamer Briefkopf von Belegen und Kassenbuch. Nur Dummy-Daten. */
class PdfBriefkopfTest {

    @Test
    void volleAngabenMitLogo() throws Exception {
        Firmeninformation firma = firma();
        firma.setTelefon("0123 456");
        firma.setEmail("info@example.com");
        firma.setWebsite("www.example.com");
        firma.setSteuernummer("12/345/678");
        firma.setUstIdNr("DE123456789");

        byte[] pdf = pdf(firma, PdfDesignPruefung.testLogo());

        assertThat(PdfDesignPruefung.anzahlBilder(pdf)).isEqualTo(1);
        assertThat(text(pdf)).isEqualTo("Max Mustermann Metallbau Musterstraße 1 12345 Musterstadt "
                + "Tel. 0123 456 · info@example.com · www.example.com "
                + "St.-Nr. 12/345/678 · USt-IdNr. DE123456789 Inhalt");
    }

    @Test
    void ohneLogoUndMitLeerenAngabenBleibenKeineTrennzeichenUebrig() throws Exception {
        Firmeninformation firma = firma();
        firma.setPlz(null);
        firma.setTelefon(" ");
        firma.setEmail(" info@example.com ");
        firma.setUstIdNr("DE123456789");

        byte[] pdf = pdf(firma, null);

        assertThat(PdfDesignPruefung.anzahlBilder(pdf)).isZero();
        assertThat(text(pdf)).isEqualTo("Max Mustermann Metallbau Musterstraße 1 Musterstadt "
                + "info@example.com USt-IdNr. DE123456789 Inhalt");
    }

    @Test
    void ohneFirmendatenStehtNurDasLogoDa() throws Exception {
        for (Firmeninformation firma : new Firmeninformation[]{null, new Firmeninformation()}) {
            byte[] pdf = pdf(firma, PdfDesignPruefung.testLogo());

            assertThat(PdfDesignPruefung.anzahlBilder(pdf)).isEqualTo(1);
            assertThat(text(pdf)).isEqualTo("Inhalt");
        }
    }

    @Test
    void ohneFirmaUndLogoWirdNichtsGesetzt() throws Exception {
        assertThat(text(pdf(null, null))).isEqualTo("Inhalt");
    }

    @Test
    void dasLogoDesFirmendesignsBleibtUnveraendert() throws Exception {
        Image logo = PdfDesignPruefung.testLogo();
        float breiteVorher = logo.getScaledWidth();

        pdf(firma(), logo);

        assertThat(logo.getScaledWidth()).isEqualTo(breiteVorher);
    }

    private static Firmeninformation firma() {
        Firmeninformation firma = new Firmeninformation();
        firma.setFirmenname("Max Mustermann Metallbau");
        firma.setStrasse("Musterstraße 1");
        firma.setPlz("12345");
        firma.setOrt("Musterstadt");
        return firma;
    }

    private static byte[] pdf(Firmeninformation firma, Image logo) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document();
        PdfWriterFabrik.writer(doc, out);
        doc.open();
        PdfBriefkopf.addBriefkopf(doc, firma, logo);
        doc.add(new Paragraph("Inhalt"));
        doc.close();
        return out.toByteArray();
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper leser = new PDFTextStripper();
            leser.setSortByPosition(true);
            return leser.getText(doc).replaceAll("\\s++", " ").trim();
        }
    }
}
