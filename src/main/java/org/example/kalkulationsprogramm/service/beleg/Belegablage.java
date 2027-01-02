package org.example.kalkulationsprogramm.service.beleg;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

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
