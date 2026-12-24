package org.example.kalkulationsprogramm.config;

import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.service.beleg.MwstSatzNachlauf;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;

/**
 * Startet den {@link MwstSatzNachlauf} nach dem Hochfahren im Hintergrund; ein Fehler stört den Betrieb nicht.
 * Abschaltbar mit {@code beleg.mwstsatz.nachlauf-on-start=false} (Tests). Nur Datenbank, keine Verbindung nach außen –
 * {@code scripts/prodkopie/abschotten.sql} braucht dafür nichts.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "beleg.mwstsatz.nachlauf-on-start", havingValue = "true", matchIfMissing = true)
public class MwstSatzNachlaufRunner {

    private final MwstSatzNachlauf nachlauf;
    private final TaskExecutor taskExecutor;

    public MwstSatzNachlaufRunner(MwstSatzNachlauf nachlauf, @Qualifier("taskExecutor") TaskExecutor taskExecutor) {
        this.nachlauf = nachlauf;
        this.taskExecutor = taskExecutor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void nachDemStart() {
        try {
            taskExecutor.execute(this::laufe);
        } catch (RuntimeException e) {
            log.error("[MwSt-Nachlauf] nicht gestartet: {}", e.getClass().getSimpleName());
        }
    }

    private void laufe() {
        try {
            nachlauf.laufe();
        } catch (RuntimeException e) {
            // Beim nächsten Start neuer Versuch.
            log.error("[MwSt-Nachlauf] fehlgeschlagen: {}", e.getClass().getSimpleName());
        }
    }
}
