package org.example.kalkulationsprogramm.service.beleg;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.service.BelegPdfService;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.extern.slf4j.Slf4j;

/** Belegdateien unter {@code {upload.path}/belege}: sicherer Pfad und Aufräumen nach einem Fehler. */
@Slf4j
public final class Belegablage {

    private Belegablage() {
    }

    /** @throws IllegalStateException wenn der Name aus dem Ordner herausführt */
    public static Path pfad(String uploadPath, String name) {
        Path basis = Path.of(uploadPath, "belege").toAbsolutePath().normalize();
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\")) {
            throw new IllegalStateException("Ungültiger gespeicherter Dateiname");
        }
        Path ziel = basis.resolve(name).normalize();
        if (!ziel.startsWith(basis) || ziel.equals(basis)) {
            throw new IllegalStateException("Ungültiger Belegpfad");
        }
        return ziel;
    }

    /**
     * Hängt ein vom Programm erzeugtes PDF als Belegdatei an. Rollt die Transaktion zurück, verschwindet die Datei.
     *
     * @throws IllegalStateException ohne Fingerabdruck; der Beleg bleibt dann unverändert, die neue Datei ist gelöscht
     */
    public static Path haengeAn(Beleg beleg, BelegPdfService.ErzeugtesPdf pdf, String uploadPath) {
        Path datei = pfad(uploadPath, pdf.gespeicherterDateiname());
        if (pdf.sha256() == null || pdf.sha256().isBlank()) {
            loesche(datei);
            throw new IllegalStateException("Fingerabdruck der Belegdatei konnte nicht erstellt werden");
        }
        loescheBeiRollback(datei);
        beleg.setGespeicherterDateiname(pdf.gespeicherterDateiname());
        beleg.setOriginalDateiname(pdf.originalDateiname());
        beleg.setMimeType(pdf.mimeType());
        beleg.setDateiHash(pdf.sha256());
        return datei;
    }

    /** Ohne laufende Transaktion passiert nichts. */
    public static void loescheBeiRollback(Path datei) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    loesche(datei);
                }
            }
        });
    }

    public static void loesche(Path datei) {
        if (datei == null) {
            return;
        }
        try {
            Files.deleteIfExists(datei);
        } catch (IOException e) {
            log.error("Belegdatei nach fehlgeschlagener Buchung konnte nicht gelöscht werden", e);
        }
    }
}
