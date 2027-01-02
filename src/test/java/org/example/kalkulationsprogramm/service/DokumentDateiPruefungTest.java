package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class DokumentDateiPruefungTest {

    private static final byte[] PDF = "%PDF-1.7".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] JPG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1 };
    private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G' };

    private static MultipartFile datei(String name, byte[] inhalt) {
        // Falscher Typ vom Browser: entscheidet nichts
        return new MockMultipartFile("datei", name, "text/html", inhalt);
    }

    @Test
    void erlaubteDateienMitBereinigtemNamen() {
        assertThat(DokumentDateiPruefung.pruefe(datei("../../etc/Rechnung Mai.pdf", PDF))).isEqualTo("Rechnung Mai.pdf");
        assertThat(DokumentDateiPruefung.pruefe(datei("..\\..\\scan.PNG", PNG))).isEqualTo("scan.PNG");
        assertThat(DokumentDateiPruefung.pruefe(datei("foto.JPEG", JPG))).isEqualTo("foto.JPEG");
        assertThat(DokumentDateiPruefung.pruefe(datei("a<script>.jpg", JPG))).isEqualTo("a_script_.jpg");
        assertThat(DokumentDateiPruefung.pruefe(datei("vorspann.pdf", ("\n\n%PDF-1.4").getBytes()))).isEqualTo("vorspann.pdf");
    }

    @Test
    void endungKommtAusDerFestenListe() {
        assertThat(DokumentDateiPruefung.endung("foto.JPEG")).isEqualTo(".jpeg");
        assertThat(DokumentDateiPruefung.endung("a.pdf/../../x")).isEmpty();
        assertThat(DokumentDateiPruefung.endung("schad.exe")).isEmpty();
    }

    @Test
    void xmlAuchMitBomUndLeerraum() {
        assertThat(DokumentDateiPruefung.pruefe(datei("x.xml", "\uFEFF \n<Invoice/>".getBytes(StandardCharsets.UTF_8)))).isEqualTo("x.xml");
        assertThat(DokumentDateiPruefung.pruefe(datei("x.xml", "<Invoice/>".getBytes(StandardCharsets.UTF_16)))).isEqualTo("x.xml");
        assertThat(DokumentDateiPruefung.pruefe(datei("x.xml", "<Invoice/>".getBytes(StandardCharsets.UTF_16LE)))).isEqualTo("x.xml");
    }

    @ParameterizedTest
    @ValueSource(strings = { "schad.exe", "rechnung.js", "rechnung", ".pdf", "/", "\\", "//", "rechnung.pdf.exe", "bild.jpg",
            "bild.png", "daten.xml" })
    void falscheEndungOderFalscherInhalt(String name) {
        assertThatThrownBy(() -> DokumentDateiPruefung.pruefe(datei(name, PDF))).isInstanceOf(UngueltigeEingabeException.class);
    }

    @ParameterizedTest
    @CsvSource({ "a.pdf,MZ kein PDF", "a.pdf,%P", "a.xml,kein XML", "a.xml,'   '" })
    void inhaltPasstNichtZurEndung(String name, String inhalt) {
        assertThatThrownBy(() -> DokumentDateiPruefung.pruefe(datei(name, inhalt.getBytes())))
                .isInstanceOf(UngueltigeEingabeException.class).hasMessageContaining("PDF");
    }

    @Test
    void leerFehlendZuLangerNameOderZuGross() {
        MultipartFile riesig = mock(MultipartFile.class);
        when(riesig.getSize()).thenReturn(DokumentDateiPruefung.HOECHSTENS_25_MB + 1);

        assertThatThrownBy(() -> DokumentDateiPruefung.pruefe(null)).isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> DokumentDateiPruefung.pruefeBis25Mb(null)).isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> DokumentDateiPruefung.pruefe(datei("a.pdf", new byte[0]))).isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> DokumentDateiPruefung.pruefe(datei("x".repeat(300) + ".pdf", PDF))).isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> DokumentDateiPruefung.pruefeBis25Mb(riesig)).hasMessageContaining("25 MB");
    }
}
