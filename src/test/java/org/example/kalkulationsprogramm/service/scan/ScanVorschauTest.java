package org.example.kalkulationsprogramm.service.scan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.service.BildVorschauService;
import org.example.kalkulationsprogramm.service.beleg.BelegUpload;
import org.example.kalkulationsprogramm.service.vorschau.PdfErsteSeiteAlsBild;
import org.example.kalkulationsprogramm.service.vorschau.UmrechnungAusgelastetException;
import org.example.kalkulationsprogramm.service.vorschau.Umrechnungsplaetze;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ScanVorschauTest {

    @TempDir Path ordner;

    private final ScanAbfrage scans = mock(ScanAbfrage.class);
    private final BelegUpload dateien = mock(BelegUpload.class);
    private final ScanVorschau vorschau =
            new ScanVorschau(scans, dateien, new BildVorschauService(), new PdfErsteSeiteAlsBild());
    private final Beleg beleg = new Beleg();
    private Path datei;

    @BeforeEach
    void vorbereiten() {
        datei = ordner.resolve("scan");
        beleg.setId(40L);
        beleg.setGespeicherterDateiname("scan");
        beleg.setMimeType("image/jpeg");
        when(scans.beleg(7L, 40L)).thenReturn(beleg);
        when(dateien.dateiPfad(beleg)).thenReturn(datei);
    }

    @Test
    void fotoWirdVerkleinert() throws Exception {
        ImageIO.write(new BufferedImage(3000, 1500, BufferedImage.TYPE_INT_RGB), "jpg", datei.toFile());

        BufferedImage bild = ImageIO.read(new ByteArrayInputStream(vorschau.vorschau(7L, 40L, null).jpeg()));

        assertThat(Math.max(bild.getWidth(), bild.getHeight())).isEqualTo(ScanVorschau.MAX_KANTE);
    }

    @Test
    void vomPdfNurDieErsteSeite() throws Exception {
        beleg.setMimeType("application/pdf");
        try (PDDocument pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.addPage(new PDPage());
            pdf.save(datei.toFile());
        }
        assertThat(vorschau.vorschau(7L, 40L, null).jpeg()).isNotEmpty();
    }

    @Test
    void unveraendertOhneUmrechnung() {
        assertThat(vorschau.vorschau(7L, 40L, "\"scan-vorschau-v1-40\"").jpeg()).isNull();
        verifyNoInteractions(dateien);
    }

    @ParameterizedTest
    @ValueSource(strings = {"image/heic", "image/webp", "text/html"})
    void nichtDarstellbareArtenHabenKeine(String typ) {
        beleg.setMimeType(typ);
        assertThat(ScanAnsicht.hatVorschau(beleg)).isFalse();
        erwarte404();
    }

    @Test
    void kaputteOderFehlendeDateiHatKeine() throws Exception {
        erwarte404();
        Files.writeString(datei, "kein Bild");
        erwarte404();
    }

    @Test
    void rechteGeltenAuchVorUnveraendert() {
        when(scans.beleg(8L, 40L)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> vorschau.vorschau(8L, 40L, "*")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void ausgelastetWirdGemeldet() {
        ScanVorschau voll = new ScanVorschau(scans, dateien, new BildVorschauService(), new PdfErsteSeiteAlsBild(),
                new Umrechnungsplaetze(0, 1));
        assertThatThrownBy(() -> voll.vorschau(7L, 40L, null)).isInstanceOf(UmrechnungAusgelastetException.class);
    }

    private void erwarte404() {
        assertThatThrownBy(() -> vorschau.vorschau(7L, 40L, null)).isInstanceOfSatisfying(
                ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
