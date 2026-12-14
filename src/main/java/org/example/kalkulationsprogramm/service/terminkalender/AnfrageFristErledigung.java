package org.example.kalkulationsprogramm.service.terminkalender;

import java.time.Clock;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.AnfrageVielleichtBeantwortet;
import org.example.kalkulationsprogramm.repository.KalenderEintragRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Erledigt den Rückmelde-Termin einer Website-Anfrage automatisch, sobald sie beantwortet ist (echte Mail an den
 * Kunden, versendetes Dokument, abgeschlossen oder Projekt) – nach demselben Kriterium wie die Glocke. Läuft nach
 * dem Commit in eigener Transaktion; Fehler landen nur im Log und stören den Mailversand nie.
 */
@Service
@Slf4j
public class AnfrageFristErledigung {

    private final KalenderEintragRepository kalenderEintragRepository;
    private final TransactionTemplate eigeneTransaktion;
    private final Clock clock;

    public AnfrageFristErledigung(KalenderEintragRepository kalenderEintragRepository,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.kalenderEintragRepository = kalenderEintragRepository;
        this.eigeneTransaktion = new TransactionTemplate(transactionManager);
        this.eigeneTransaktion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void anfrageVielleichtBeantwortet(AnfrageVielleichtBeantwortet ereignis) {
        try {
            eigeneTransaktion.executeWithoutResult(status -> kalenderEintragRepository
                    .erledigeBeantworteteFristen(ereignis.anfrageId(), LocalDateTime.now(clock)));
        } catch (RuntimeException e) {
            log.warn("Rückmelde-Termin zu Anfrage {} konnte nicht erledigt werden ({})", ereignis.anfrageId(),
                    e.getClass().getSimpleName());
        }
    }
}
