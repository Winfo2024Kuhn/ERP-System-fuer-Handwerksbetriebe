package org.example.kalkulationsprogramm.service.pdf;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import lombok.extern.slf4j.Slf4j;

/**
 * Liest den sichtbaren Text einer PDF, ohne KI und ohne Texterkennung (ein Scan hat keinen Text).
 * Scheitert nie: Fehlt die Datei, ist sie zu groß, defekt oder mit Passwort geschützt, ist der Text leer.
 */
@Slf4j
public final class PdfText {

    private PdfText() {
    }

    /**
     * Text der ersten Seiten, Zeilen getrennt.
     *
     * @param maxSeiten mehr Seiten werden nicht gelesen
     * @param maxBytes  größere Dateien werden gar nicht erst geöffnet
     * @return nie {@code null}; leer auch, wenn sich die Datei nicht lesen lässt
     */
    public static String ersteSeiten(Path pdf, int maxSeiten, long maxBytes) {
        return lies(pdf, maxSeiten, maxBytes).orElse("");
    }

    /**
     * Wie {@link #ersteSeiten}, unterscheidet aber „nicht lesbar“ von „gelesen, kein Text“ (Scan).
     *
     * @return leer, wenn die Datei fehlt, zu groß, defekt oder mit Passwort geschützt ist
     */
    public static Optional<String> lies(Path pdf, int maxSeiten, long maxBytes) {
        if (pdf == null || !Files.isRegularFile(pdf)) {
            return Optional.empty();
        }
        try {
            if (Files.size(pdf) > maxBytes) {
                return Optional.empty();
            }
            try (PDDocument dokument = Loader.loadPDF(pdf.toFile(), IOUtils.createTempFileOnlyStreamCache())) {
                PDFTextStripper leser = new PDFTextStripper();
                leser.setStartPage(1);
                leser.setEndPage(maxSeiten);
                return Optional.of(leser.getText(dokument));
            }
        } catch (IOException | RuntimeException | StackOverflowError e) {
            // Nur die Fehlerart: Pfad und Inhalt tragen Namen aus der Rechnung (DSGVO).
            log.debug("PDF-Text nicht lesbar: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
