package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.ZeugnisDokumentGespeichert;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.extern.slf4j.Slf4j;

/**
 * Arbeit nach dem Commit in einem eigenen Thread: das Aufteilen durch die KI und der erste Teil für ein neues
 * oder nicht lesbares Zeugnis. Vorher sähe der andere Thread das Zeugnis noch nicht.
 */
@Slf4j
@Component
class ZeugnisListener {

    private final ZeugnisLesen lesen;
    private final ZeugnisAblage ablage;
    private final TaskExecutor kiThread;
    private final TaskExecutor allgemein;

    ZeugnisListener(ZeugnisLesen lesen, ZeugnisAblage ablage, @Qualifier("zeugnisExecutor") TaskExecutor kiThread,
            @Qualifier("taskExecutor") TaskExecutor allgemein) {
        this.lesen = lesen;
        this.ablage = ablage;
        this.kiThread = kiThread;
        this.allgemein = allgemein;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void teileAuf(ZeugnisLaufAngefordert ereignis) {
        starte(kiThread, ereignis.dokumentId(), id -> lesen.lies(id, ereignis.version()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void sichere(ZeugnisDokumentGespeichert ereignis) {
        starte(allgemein, ereignis.dokumentId(), ablage::sichere);
    }

    /** Auch wenn die Transaktion des Auslesens zurückgerollt ist, gerade dann. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMPLETION, fallbackExecution = true)
    public void meldeNichtGelesen(ZeugnisAuslesenGescheitert ereignis) {
        starte(allgemein, ereignis.dokumentId(), ablage::auslesenGescheitert);
    }

    private static void starte(TaskExecutor thread, Long dokumentId, Consumer<Long> aufgabe) {
        try {
            thread.execute(() -> {
                try {
                    aufgabe.accept(dokumentId);
                } catch (RuntimeException e) {
                    protokolliere(dokumentId, e);
                }
            });
        } catch (TaskRejectedException e) {
            protokolliere(dokumentId, e);
        }
    }

    /** Nur ID und Fehlerart (DSGVO). */
    private static void protokolliere(Long dokumentId, RuntimeException e) {
        log.warn("[Zeugnis] Dokument {} nicht verarbeitet: {}", dokumentId, e.getClass().getSimpleName());
    }
}
