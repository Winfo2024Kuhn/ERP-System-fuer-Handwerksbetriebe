package org.example.kalkulationsprogramm.service.zeugnis;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.ZeugnisAufteilung;
import org.example.kalkulationsprogramm.domain.ZeugnisDokumentGespeichert;
import org.example.kalkulationsprogramm.repository.ZeugnisAufteilungRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.extern.slf4j.Slf4j;

/**
 * Arbeit nach dem Commit in einem eigenen Thread: gelesene Zeilen übernehmen, das Aufteilen durch die KI und der
 * erste Teil für ein neues oder nicht lesbares Zeugnis. Vorher sähe der andere Thread das Zeugnis noch nicht. Was dabei
 * ausfällt (Sperre nicht bekommen, Neustart), holt {@link #holeNach} nach.
 */
@Slf4j
@Component
class ZeugnisListener {

    private static final Limit HOECHSTENS = Limit.of(100);

    /** Eingereiht oder gerade in Arbeit, damit das Nachholen nichts doppelt einreiht. Nach einem Neustart leer. */
    private final Set<ZeugnisLaufAngefordert> eingereiht = ConcurrentHashMap.newKeySet();
    private final ZeugnisAufteilungRepository aufteilungen;
    private final Clock uhr;
    private final ZeugnisLesen lesen;
    private final ZeugnisAblage ablage;
    private final TaskExecutor kiThread;
    private final TaskExecutor allgemein;

    ZeugnisListener(ZeugnisLesen lesen, ZeugnisAblage ablage, @Qualifier("zeugnisExecutor") TaskExecutor kiThread,
            @Qualifier("taskExecutor") TaskExecutor allgemein, ZeugnisAufteilungRepository aufteilungen, Clock uhr) {
        this.lesen = lesen;
        this.ablage = ablage;
        this.kiThread = kiThread;
        this.allgemein = allgemein;
        this.aufteilungen = aufteilungen;
        this.uhr = uhr;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void teileAuf(ZeugnisLaufAngefordert ereignis) {
        if (!eingereiht.add(ereignis)) {
            return;
        }
        boolean angenommen = starte(kiThread, ereignis.dokumentId(), id -> {
            try {
                lesen.lies(id, ereignis.version());
            } finally {
                eingereiht.remove(ereignis);
            }
        });
        if (!angenommen) {
            eingereiht.remove(ereignis);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void uebernimm(ZeugnisGelesen ereignis) {
        starte(allgemein, ereignis.dokumentId(), ablage::uebernimm);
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

    /** Ein wartender Lauf gilt nie als gescheitert; er muss deshalb nach einem Neustart von selbst weitergehen. */
    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void holeNach() {
        aufteilungen.findeWartende(HOECHSTENS)
                .forEach(a -> teileAuf(new ZeugnisLaufAngefordert(a.getDokumentId(), a.getVersion())));
        aufteilungen.findeLiegengebliebene(LocalDateTime.now(uhr).minus(ZeugnisAufteilung.LAUF_HOECHSTENS), HOECHSTENS)
                .forEach(id -> starte(allgemein, id, ablage::holeNach));
    }

    private static boolean starte(TaskExecutor thread, Long dokumentId, Consumer<Long> aufgabe) {
        try {
            thread.execute(() -> {
                try {
                    aufgabe.accept(dokumentId);
                } catch (RuntimeException e) {
                    protokolliere(dokumentId, e);
                }
            });
            return true;
        } catch (TaskRejectedException e) {
            protokolliere(dokumentId, e);
            return false;
        }
    }

    /** Nur ID und Fehlerart (DSGVO). */
    private static void protokolliere(Long dokumentId, RuntimeException e) {
        log.warn("[Zeugnis] Dokument {} nicht verarbeitet: {}", dokumentId, e.getClass().getSimpleName());
    }
}
