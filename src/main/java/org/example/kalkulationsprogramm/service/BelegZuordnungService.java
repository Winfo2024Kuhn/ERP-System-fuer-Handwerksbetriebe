package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.dokumentanalyse.BelegVerknuepfung;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Eine Stelle für „Beleg ist da → passende Bestellung suchen“.
 *
 * <p>Rechnungen, Lieferscheine und Auftragsbestätigungen kommen über viele Wege
 * ins System: Mail-Anhang, Upload beim Lieferanten, „Rechnung hochladen“ in der
 * Bestellübersicht und den Belegscanner am Handy. Jeder Weg ruft am Ende diesen
 * Service auf, damit der Beleg in seine Dokumentenkette findet. Entschieden wird
 * im {@link LieferantDokumentAbgleich}. Ob aus einem gescannten Beleg überhaupt ein
 * Lieferanten-Dokument wird, regelt {@code service/beleg/BelegKette}.
 *
 * <p>Fehler beim Zuordnen werden nur protokolliert: Der Beleg selbst ist dann
 * trotzdem gespeichert. Von allein nachgeholt wird die Zuordnung nicht (beim Start läuft das Neu-Verknüpfen
 * nur einmal je Abgleich-Version): Der Beleg steht weiter als Vorschlag in der Bestellübersicht, und ein
 * Admin kann mit {@code POST /api/lieferant-dokumente/relink-all} neu verknüpfen.
 */
@Slf4j
@Service
public class BelegZuordnungService {

    private final DokumentAnalyseService analyseService;
    private final BelegVerknuepfung verknuepfung;
    private final LieferantDokumentRepository lieferantDokumentRepository;
    private final TransactionTemplate neueTransaktion;
    private final TaskExecutor taskExecutor;

    public BelegZuordnungService(DokumentAnalyseService analyseService, BelegVerknuepfung verknuepfung,
            LieferantDokumentRepository lieferantDokumentRepository,
            PlatformTransactionManager transactionManager,
            @Qualifier("taskExecutor") TaskExecutor taskExecutor) {
        this.analyseService = analyseService;
        this.verknuepfung = verknuepfung;
        this.lieferantDokumentRepository = lieferantDokumentRepository;
        this.neueTransaktion = new TransactionTemplate(transactionManager);
        this.neueTransaktion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.taskExecutor = taskExecutor;
    }

    /**
     * Beleg ist da → Kette suchen: verknüpft das Dokument mit seinen Vorgängern
     * und mit Nachfolgern, die schon auf es warten. Ohne Lieferant, Geschäftsdaten
     * oder ID passiert nichts.
     *
     * <p>Läuft erst nach dem Commit des Aufrufers und in eigener Transaktion: Ein
     * Fehler beim Einordnen darf weder den Mail-Import noch die KI-Auslesung oder
     * den Upload zurückrollen. Ohne laufende Transaktion sofort.
     */
    public void ordneEin(LieferantDokument dokument) {
        if (dokument == null || dokument.getId() == null || dokument.getLieferant() == null
                || dokument.getGeschaeftsdaten() == null) {
            return;
        }
        Long dokumentId = dokument.getId();
        nachCommit(() -> {
            try {
                neueTransaktion.executeWithoutResult(status -> lieferantDokumentRepository.findById(dokumentId)
                        .ifPresent(verknuepfung::performRelink));
            } catch (RuntimeException e) {
                // Nur ID und Fehlertyp (DSGVO). Wird nicht von allein nachgeholt, siehe Klasse.
                log.warn("[Zuordnung] Dokument {} konnte nicht eingeordnet werden: {}",
                        dokumentId, e.getClass().getSimpleName());
            }
        });
    }

    /**
     * Ein frisch hochgeladenes Dokument im Hintergrund auslesen (ZUGFeRD/XML/KI)
     * und danach einordnen. Startet erst nach dem Speichern, sonst sähe der
     * Hintergrund-Thread das Dokument noch nicht.
     */
    public void analysiereUndOrdneEinNachCommit(Long dokumentId) {
        if (dokumentId == null) {
            return;
        }
        nachCommit(() -> taskExecutor.execute(() -> {
            try {
                LieferantDokument verweis = new LieferantDokument();
                verweis.setId(dokumentId);
                // Liest aus, speichert die Geschäftsdaten und verknüpft in beide Richtungen.
                analyseService.analysiereDokument(verweis);
            } catch (RuntimeException e) {
                log.warn("[Zuordnung] Analyse von Dokument {} fehlgeschlagen: {}",
                        dokumentId, e.getClass().getSimpleName());
            }
        }));
    }

    /** Führt die Aufgabe nach dem Commit der laufenden Transaktion aus – ohne Transaktion sofort. */
    private static void nachCommit(Runnable aufgabe) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    aufgabe.run();
                }
            });
        } else {
            aufgabe.run();
        }
    }
}
