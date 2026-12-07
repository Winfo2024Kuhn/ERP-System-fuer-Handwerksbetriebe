package org.example.kalkulationsprogramm.service.pdf;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.extern.slf4j.Slf4j;

/**
 * PDFs in genau einem Ordner: immer unter einem neuen UUID-Namen ({@code <uuid>.pdf}), nie unter dem
 * Namen, den Browser oder E-Mail mitbringen. Namen, die aus dem Ordner herausführen, finden und löschen
 * nie etwas (Path-Traversal). Gemeinsamer Baustein für {@code LohnabrechnungDateiablage} und
 * {@code BgBescheidDateiablage}; kein Spring-Bean, der Ordner kommt vom Aufrufer.
 */
@Slf4j
public final class PdfOrdnerAblage {

    private final Path ordner;

    public PdfOrdnerAblage(Path ordner) {
        this.ordner = ordner.toAbsolutePath().normalize();
    }

    /** Die Datei zu einem gespeicherten Namen; leer, wenn es sie nicht gibt oder der Name hinausführt. */
    public Optional<Path> finde(String gespeicherterName) {
        Optional<Path> datei = imOrdner(gespeicherterName);
        return datei.filter(Files::isRegularFile);
    }

    /** Speichert die PDF und liefert den gespeicherten Namen. */
    public String speichere(byte[] pdf) throws IOException {
        Files.createDirectories(ordner);
        String name = UUID.randomUUID() + ".pdf";
        Path ziel = ordner.resolve(name).normalize();
        if (!ziel.startsWith(ordner)) {
            throw new IOException("Ungültiger Ablagepfad");
        }
        Files.write(ziel, pdf);
        return name;
    }

    /** Wie {@link #speichere}, wirft aber ungeprüft. */
    public String speichereOderWirf(byte[] pdf) {
        try {
            return speichere(pdf);
        } catch (IOException e) {
            throw new UncheckedIOException("PDF konnte nicht gespeichert werden", e);
        }
    }

    /**
     * Speichert die PDF und löscht sie wieder, wenn die laufende Transaktion zurückgerollt wird. Ohne
     * Transaktion wie {@link #speichereOderWirf}.
     */
    public String speichereBisZumRollback(byte[] pdf) {
        String name = speichereOderWirf(pdf);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        loesche(name);
                    }
                }
            });
        }
        return name;
    }

    /** Löscht eine abgelegte PDF; Namen, die aus dem Ordner herausführen, werden ignoriert. */
    public void loesche(String gespeicherterName) {
        try {
            Optional<Path> datei = imOrdner(gespeicherterName);
            if (datei.isPresent()) {
                Files.deleteIfExists(datei.get());
            }
        } catch (IOException | RuntimeException e) {
            log.warn("[PDF-Ablage] PDF konnte nicht gelöscht werden: {}", e.getClass().getSimpleName());
        }
    }

    private Optional<Path> imOrdner(String gespeicherterName) {
        if (gespeicherterName == null || gespeicherterName.isBlank()) {
            return Optional.empty();
        }
        Path datei = ordner.resolve(gespeicherterName).normalize();
        if (!datei.startsWith(ordner) || datei.equals(ordner)) {
            log.warn("[PDF-Ablage] Ungültiger Dateiname abgelehnt");
            return Optional.empty();
        }
        return Optional.of(datei);
    }
}
