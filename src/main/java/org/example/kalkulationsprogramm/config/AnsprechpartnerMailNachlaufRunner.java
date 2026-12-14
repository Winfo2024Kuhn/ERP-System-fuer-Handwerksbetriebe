package org.example.kalkulationsprogramm.config;

import org.example.kalkulationsprogramm.service.lieferantansprechpartner.AnsprechpartnerMailNachlauf;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Startet den einmaligen {@link AnsprechpartnerMailNachlauf} nach dem Hochfahren im Hintergrund (blockiert den
 * Start nicht) und versucht es nachts erneut, solange er nicht erledigt ist – etwa weil die Tagesgrenze für
 * die Dokument-Analyse erreicht war. Ist er erledigt, tun beide Auslöser nichts mehr.
 *
 * <p>Abschaltbar mit {@code lieferant.ansprechpartner.mail-nachlauf-on-start=false} (Tests).</p>
 */
@Configuration
@ConditionalOnProperty(name = "lieferant.ansprechpartner.mail-nachlauf-on-start", havingValue = "true",
        matchIfMissing = true)
public class AnsprechpartnerMailNachlaufRunner {

    private final AnsprechpartnerMailNachlauf nachlauf;
    private final TaskExecutor taskExecutor;

    public AnsprechpartnerMailNachlaufRunner(AnsprechpartnerMailNachlauf nachlauf,
            @Qualifier("taskExecutor") TaskExecutor taskExecutor) {
        this.nachlauf = nachlauf;
        this.taskExecutor = taskExecutor;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(210) // nach den übrigen Start-Aufgaben
    public void nachDemStart() {
        taskExecutor.execute(nachlauf::nachholenFallsNoetig);
    }

    /**
     * Nächtlicher Wiederholversuch, solange der Nachlauf nicht erledigt ist (sonst sofort fertig). Läuft im
     * Hintergrund-Pool, damit die Sekunden je KI-Analyse nicht den Scheduler-Thread der übrigen Aufgaben belegen.
     */
    @Scheduled(cron = "0 30 3 * * *", zone = "Europe/Berlin")
    public void naechtlich() {
        taskExecutor.execute(nachlauf::nachholenFallsNoetig);
    }
}
