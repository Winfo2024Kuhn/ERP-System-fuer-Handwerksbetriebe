package org.example.kalkulationsprogramm.service.textbezug;

import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.extern.slf4j.Slf4j;

/**
 * Startet nach dem Einordnen eines Belegs oder dem Neu-Verknüpfen eines Lieferanten die Suche im PDF-Text ({@link RechnungTextbezug}). Erst nach
 * dem Commit, sonst sähe der andere Thread den Beleg noch nicht, und in einem eigenen
 * Hintergrund-Thread ({@code textbezugExecutor}), weil das Lesen vieler PDFs den Mail-Import oder andere
 * Aufgaben sonst aufhielte. Ein Fehler wird nur protokolliert.
 */
@Component
@Slf4j
public class TextbezugListener {

    private final RechnungTextbezug textbezug;
    private final TaskExecutor taskExecutor;

    public TextbezugListener(RechnungTextbezug textbezug,
            @Qualifier("textbezugExecutor") TaskExecutor taskExecutor) {
        this.textbezug = textbezug;
        this.taskExecutor = taskExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void nachEinordnung(BelegEingeordnet ereignis) {
        starte("Dokument", ereignis.dokumentId(), textbezug::pruefe);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void nachNeuVerknuepfen(LieferantNeuVerknuepft ereignis) {
        starte("Lieferant", ereignis.lieferantId(), textbezug::pruefeLieferant);
    }

    private void starte(String art, Long id, Consumer<Long> suche) {
        if (id == null) {
            return;
        }
        try {
            taskExecutor.execute(() -> {
                try {
                    suche.accept(id);
                } catch (RuntimeException e) {
                    protokolliere(art, id, e);
                }
            });
        } catch (TaskRejectedException e) {
            // Nur beim Herunterfahren: Die Warteschlange ist unbegrenzt
            protokolliere(art, id, e);
        }
    }

    /** Nur ID und Fehlerart (DSGVO). */
    private static void protokolliere(String art, Long id, RuntimeException e) {
        log.warn("[Textbezug] {} {} nicht geprüft: {}", art, id, e.getClass().getSimpleName());
    }
}
