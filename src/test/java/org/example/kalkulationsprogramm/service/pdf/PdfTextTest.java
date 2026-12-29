package org.example.kalkulationsprogramm.service.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.example.kalkulationsprogramm.service.textbezug.TestRechnungPdf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PdfTextTest {

    private static final long EIN_MB = 1024L * 1024;

    @TempDir
    Path ordner;

    @Test
    void liestDenTextNurBisZurSeitengrenze() throws Exception {
        Path pdf = TestRechnungPdf.schreibe(ordner.resolve("a.pdf"), "Seite eins", "Seite zwei", "Seite drei");

        assertThat(PdfText.ersteSeiten(pdf, 2, EIN_MB)).contains("Seite eins", "Seite zwei").doesNotContain("drei");
    }

    @Test
    void fehlendeUndZuGrosseDateiErgibtLeerenText() throws Exception {
        Path pdf = TestRechnungPdf.schreibe(ordner.resolve("b.pdf"), "Text");

        assertThat(PdfText.ersteSeiten(null, 2, EIN_MB)).isEmpty();
        assertThat(PdfText.ersteSeiten(ordner.resolve("fehlt.pdf"), 2, EIN_MB)).isEmpty();
        assertThat(PdfText.ersteSeiten(pdf, 2, 10)).isEmpty();
    }

    @Test
    void unterscheidetScanOhneTextVonNichtLesbar() throws Exception {
        Path defekt = Files.writeString(ordner.resolve("d.pdf"), "%PDF-1.7\nkein Inhalt");
        Path scan = TestRechnungPdf.schreibe(ordner.resolve("s.pdf"), "");

        assertThat(PdfText.lies(defekt, 2, EIN_MB)).isEmpty();
        assertThat(PdfText.lies(scan, 2, 10)).isEmpty();
        assertThat(PdfText.lies(scan, 2, EIN_MB)).hasValueSatisfying(text -> assertThat(text).isBlank());
    }

    @Test
    void defekteGeschuetzteUndTextlosePdfErgibtLeerenText() throws Exception {
        Path defekt = Files.writeString(ordner.resolve("defekt.pdf"), "%PDF-1.7\nkein Inhalt");
        Path passwort = TestRechnungPdf.schreibeMitPasswort(ordner.resolve("passwort.pdf"), "AU-2026-1234");
        Path ohneText = TestRechnungPdf.schreibe(ordner.resolve("scan.pdf"), "");

        assertThat(PdfText.ersteSeiten(defekt, 2, EIN_MB)).isEmpty();
        assertThat(PdfText.ersteSeiten(passwort, 2, EIN_MB)).isEmpty();
        assertThat(PdfText.ersteSeiten(ohneText, 2, EIN_MB)).isBlank();
    }
}
