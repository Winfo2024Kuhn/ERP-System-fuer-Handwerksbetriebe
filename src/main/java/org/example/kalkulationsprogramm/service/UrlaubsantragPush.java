package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Push an die Geräte des Mitarbeiters, wenn über seinen Antrag entschieden wurde – erst NACH dem Commit. So bekommt
 * niemand „genehmigt“ aufs Handy, wenn das Speichern noch scheitert, und die Sperre auf den Mitarbeiter
 * (Saldo-Neuberechnung) hängt nicht an langsamen Push-Diensten. Die Handy-App zeigt die Entscheidung zusätzlich in der Glocke.
 *
 * <p>Der Titel bleibt neutral („Antrag genehmigt“), weil er auf dem Sperrbildschirm steht; die Art steht erst im Text.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UrlaubsantragPush {

    private final WebPushService webPushService;

    /** @param entscheidung „genehmigt“, „abgelehnt“ oder „vom Büro storniert“ */
    public void entschieden(Urlaubsantrag antrag, String entscheidung) {
        senden(antrag, "Antrag " + entscheidung, antragVomBis(antrag) + " wurde " + entscheidung + ".");
    }

    public void rueckzugGenehmigt(Urlaubsantrag antrag) {
        entschieden(antrag, "zurückgezogen");
    }

    public void rueckzugAbgelehnt(Urlaubsantrag antrag) {
        senden(antrag, "Zurückziehen abgelehnt", "Zurückziehen abgelehnt. " + antragVomBis(antrag) + " bleibt bestehen.");
    }

    private static String antragVomBis(Urlaubsantrag antrag) {
        return UrlaubsantragTexte.antragMitArtikel(antrag.getTyp()) + " vom " + UrlaubsantragTexte.zeitraum(antrag);
    }

    private void senden(Urlaubsantrag antrag, String titel, String text) {
        Long mitarbeiterId = antrag.getMitarbeiter().getId();
        Runnable senden = () -> webPushService.notifyMitarbeiter(mitarbeiterId, titel, text, "/zeiterfassung/urlaub");
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            senden.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                // Spring reicht Fehler aus afterCommit an den Aufrufer durch – die Entscheidung ist aber schon
                // gespeichert und darf nicht als 500 enden.
                try {
                    senden.run();
                } catch (RuntimeException e) {
                    log.warn("Push nach Entscheidung fehlgeschlagen: {}", e.getMessage());
                }
            }
        });
    }
}
