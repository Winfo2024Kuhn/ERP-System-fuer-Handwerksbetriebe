package org.example.kalkulationsprogramm.config;

import org.example.kalkulationsprogramm.service.signatur.SignaturAbgleich;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;

import lombok.extern.slf4j.Slf4j;

/**
 * Bringt nach dem Hochfahren alle Signaturen auf den Stand des Firmenstandards: holt fehlgeschlagene Abgleiche nach und
 * zieht Änderungen am Aufbau aus einem Programm-Update ein. Ohne Firmenstandard passiert nichts. Abschaltbar mit
 * {@code signatur.abgleich-on-start=false} (Tests). Nur Datenbank, keine Verbindung nach außen –
 * {@code scripts/prodkopie/abschotten.sql} braucht dafür nichts.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "signatur.abgleich-on-start", havingValue = "true", matchIfMissing = true)
public class SignaturAbgleichRunner {

    private final SignaturAbgleich abgleich;
    private final TaskExecutor taskExecutor;

    public SignaturAbgleichRunner(SignaturAbgleich abgleich, @Qualifier("taskExecutor") TaskExecutor taskExecutor) {
        this.abgleich = abgleich;
        this.taskExecutor = taskExecutor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void nachDemStart() {
        try {
            taskExecutor.execute(this::laufe);
        } catch (RuntimeException e) {
            log.error("[Signaturen] Abgleich nicht gestartet: {}", e.getClass().getSimpleName());
        }
    }

    private void laufe() {
        try {
            abgleich.alle();
        } catch (RuntimeException e) {
            // Beim nächsten Start neuer Versuch.
            log.error("[Signaturen] Abgleich fehlgeschlagen: {}", e.getClass().getSimpleName());
        }
    }
}
