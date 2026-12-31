package org.example.kalkulationsprogramm.service.lohn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;


import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungEingaben.LohnPdf;
import org.example.kalkulationsprogramm.service.pdf.TestPdfs;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** Gemeinsame Prüfung von Bruttolohn und PDF für Nachtragen, Bearbeiten und KI-Vorschlag. */
class LohnabrechnungEingabenTest {

    private static MockMultipartFile datei(String name, byte[] inhalt) {
        return new MockMultipartFile("datei", name, "application/pdf", inhalt);
    }

    // ==================== Bruttolohn ====================

    @Test
    void bruttoMussGroesserNullSein() {
        assertThatThrownBy(() -> LohnabrechnungEingaben.gueltigerBrutto(null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte einen Bruttolohn größer als 0 eintragen.");
        assertThatThrownBy(() -> LohnabrechnungEingaben.gueltigerBrutto(new BigDecimal("-1")))
                .hasMessage("Bitte einen Bruttolohn größer als 0 eintragen.");
        assertThatThrownBy(() -> LohnabrechnungEingaben.gueltigerBrutto(BigDecimal.ZERO))
                .hasMessage("Bitte einen Bruttolohn größer als 0 eintragen.");
    }

    @Test
    void bruttoHoechstensZweiNachkommastellenUndEineMillion() {
        assertThatThrownBy(() -> LohnabrechnungEingaben.gueltigerBrutto(new BigDecimal("3000.555")))
                .hasMessage("Bitte den Bruttolohn mit höchstens zwei Nachkommastellen eintragen.");
        assertThatThrownBy(() -> LohnabrechnungEingaben.gueltigerBrutto(new BigDecimal("1000000.01")))
                .hasMessage("Der Bruttolohn ist zu hoch. Bitte den Betrag prüfen.");
        BigDecimal brutto = LohnabrechnungEingaben.gueltigerBrutto(new BigDecimal("2879.800"));
        assertThat(brutto).isEqualByComparingTo("2879.80");
        assertThat(brutto.scale()).isEqualTo(2);
    }

    // ==================== PDF ====================

    @Test
    void ohneOderMitLeererDateiKeinePdf() {
        assertThat(LohnabrechnungEingaben.pdfAus(null, "1")).isNull();
        assertThat(LohnabrechnungEingaben.pdfAus(datei("", new byte[0]), "1")).isNull();
    }

    @Test
    void ganzePdfBleibtUnveraendert() {
        byte[] pdf = TestPdfs.mitSeiten(3);

        LohnPdf ergebnis = LohnabrechnungEingaben.pdfAus(datei("../../Lohn November.pdf", pdf), "  ");

        assertThat(ergebnis.inhalt()).isEqualTo(pdf);
        assertThat(ergebnis.seitenGesamt()).isEqualTo(3);
        assertThat(ergebnis.anzeigeName()).isEqualTo("Lohn November.pdf");
    }

    @Test
    void mitSeitenNurDieseSeiten() {
        LohnPdf ergebnis = LohnabrechnungEingaben.pdfAus(datei("sammel.pdf", TestPdfs.mitSeiten(12)), "3-4");

        assertThat(TestPdfs.seitenNummern(ergebnis.inhalt())).containsExactly(3, 4);
        assertThat(ergebnis.seitenGesamt()).isEqualTo(12);
    }

    @Test
    void seitenAusserhalbOderFalschesFormat400() {
        assertThatThrownBy(() -> LohnabrechnungEingaben.pdfAus(datei("a.pdf", TestPdfs.mitSeiten(2)), "3"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Seite 3 gibt es in der PDF nicht. Sie hat 2 Seiten.");
        assertThatThrownBy(() -> LohnabrechnungEingaben.pdfAus(datei("a.pdf", TestPdfs.mitSeiten(2)), "eins"))
                .hasMessage("Bitte die Seiten so angeben: 1 oder 1-2 oder 1,3.");
    }

    @Test
    void keinPdfInhaltAuchMitPdfEndung() {
        assertThatThrownBy(() -> LohnabrechnungEingaben.pdfAus(
                datei("lohn.pdf", "<html><script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)), null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte eine PDF-Datei auswählen.");
    }

    @Test
    void kaputtePdfMitPdfAnfang() {
        assertThatThrownBy(() -> LohnabrechnungEingaben.pdfAus(
                datei("lohn.pdf", "%PDF-1.7 kaputt".getBytes(StandardCharsets.US_ASCII)), null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte eine PDF-Datei auswählen.");
    }

    @Test
    void passwortPdf400() {
        assertThatThrownBy(() -> LohnabrechnungEingaben.pdfAus(datei("lohn.pdf", TestPdfs.mitPasswort()), null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.");
    }

    @Test
    void hoechstens20Megabyte() {
        byte[] gross = new byte[20 * 1024 * 1024 + 1];
        System.arraycopy("%PDF-".getBytes(StandardCharsets.US_ASCII), 0, gross, 0, 5);

        assertThatThrownBy(() -> LohnabrechnungEingaben.pdfAus(datei("gross.pdf", gross), null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die Datei ist zu groß (höchstens 20 MB).");
    }
    @Test
    void langerDateinameWirdAuf255ZeichenGekuerztEndungBleibt() {
        String lang = "Lohnabrechnung Max Mustermann " + "x".repeat(400) + ".pdf";

        String name = LohnabrechnungEingaben.pdfAus(datei(lang, TestPdfs.mitSeiten(1)), null).anzeigeName();

        assertThat(name).hasSize(255).startsWith("Lohnabrechnung Max Mustermann xxx").endsWith("xxx.pdf");
    }

    @Test
    void langerDateinameOhneEndungWirdNurGekuerzt() {
        String name = LohnabrechnungEingaben.pdfAus(datei("y".repeat(300), TestPdfs.mitSeiten(1)), null)
                .anzeigeName();

        assertThat(name).isEqualTo("y".repeat(255));
    }

    @Test
    void kurzerDateinameBleibtUnveraendert() {
        assertThat(LohnabrechnungEingaben.pdfAus(datei("Lohn.PDF", TestPdfs.mitSeiten(1)), null).anzeigeName())
                .isEqualTo("Lohn.PDF");
    }

    // ==================== Laufzeitfehler aus PDFBox ====================

    @Test
    void laufzeitfehlerAusPdfBoxBeimZuschneidenGibtKeinePdfStatt500() {
        assertThatThrownBy(() -> LohnabrechnungEingaben.pdfAus(
                datei("lohn.pdf", TestPdfs.mitKaputtemSeitenbaum()), "1-2"))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte eine PDF-Datei auswählen.");
    }

    // ==================== Seiten Pflicht ab 2 Seiten ====================

    @Test
    void mehrseitigePdfOhneSeitenFuerEinePersonGibt400() {
        for (String leer : new String[] {null, "", "  "}) {
            assertThatThrownBy(() -> LohnabrechnungEingaben.pdfFuerPerson(
                    datei("sammel.pdf", TestPdfs.mitSeiten(3)), leer, "Max Mustermann"))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Die PDF hat 3 Seiten. Bitte die Seiten für Max Mustermann angeben.");
        }
    }

    @Test
    void einseitigePdfDarfOhneSeitenBleiben() {
        LohnPdf pdf = LohnabrechnungEingaben.pdfFuerPerson(datei("lohn.pdf", TestPdfs.mitSeiten(1)), "",
                "Max Mustermann");

        assertThat(pdf.seitenGesamt()).isEqualTo(1);
    }

    @Test
    void mehrseitigePdfMitSeitenUndOhneDateiSindErlaubt() {
        LohnPdf pdf = LohnabrechnungEingaben.pdfFuerPerson(datei("sammel.pdf", TestPdfs.mitSeiten(3)), "2",
                "Max Mustermann");

        assertThat(TestPdfs.seitenNummern(pdf.inhalt())).containsExactly(2);
        assertThat(LohnabrechnungEingaben.pdfFuerPerson(null, null, "Max Mustermann")).isNull();
    }

    // ==================== Geöffnete PDF (Sammel-Ablage) ====================

    @Test
    void geoeffnetePdfSchneidetMehrfachAusDerselbenDatei() throws Exception {
        try (LohnabrechnungEingaben.OffenePdf pdf = LohnabrechnungEingaben.oeffne(
                datei("Sammel November.pdf", TestPdfs.mitSeiten(4)))) {
            assertThat(pdf.seitenGesamt()).isEqualTo(4);
            assertThat(pdf.anzeigeName()).isEqualTo("Sammel November.pdf");
            assertThat(TestPdfs.seitenNummern(pdf.seiten(List.of(1)))).containsExactly(1);
            assertThat(TestPdfs.seitenNummern(pdf.seiten(List.of(3, 4)))).containsExactly(3, 4);
        }
    }

    @Test
    void oeffnenOhneDateiGibtKeinePdf() {
        assertThatThrownBy(() -> LohnabrechnungEingaben.oeffne(null))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Bitte eine PDF-Datei auswählen.");
    }
}
