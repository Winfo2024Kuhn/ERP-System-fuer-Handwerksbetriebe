package org.example.kalkulationsprogramm.service.bgbescheid;

import java.nio.file.Path;
import java.util.Optional;

import org.example.kalkulationsprogramm.service.pdf.PdfOrdnerAblage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Ablage der BG-Bescheid-PDFs im Ordner {@code file.bg-bescheid-dir} (Standard {@code uploads/bg-bescheide}),
 * immer unter neuem UUID-Namen ({@link PdfOrdnerAblage}). Ersetzte PDFs werden nie gelöscht, sie bleiben
 * als frühere Fassung abrufbar.
 */
@Component
public class BgBescheidDateiablage {

    private final PdfOrdnerAblage ordner;

    public BgBescheidDateiablage(@Value("${file.bg-bescheid-dir:uploads/bg-bescheide}") String ordner) {
        this.ordner = new PdfOrdnerAblage(Path.of(ordner));
    }

    /** Die Datei zu einem gespeicherten Namen; leer ohne Datei oder bei Namen, die aus dem Ordner führen. */
    public Optional<Path> finde(String gespeicherterName) {
        return ordner.finde(gespeicherterName);
    }

    /** Speichert die PDF; wird die laufende Transaktion zurückgerollt, verschwindet sie wieder. */
    public String speichereBisZumRollback(byte[] pdf) {
        return ordner.speichereBisZumRollback(pdf);
    }
}
