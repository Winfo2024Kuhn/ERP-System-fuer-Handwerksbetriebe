package org.example.kalkulationsprogramm.util;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Aufgaben, die erst nach dem Commit laufen dürfen (z. B. Zwischenspeicher verwerfen), oder nur beim Rollback. */
public final class NachCommit {

    private NachCommit() {
    }

    /**
     * Führt die Aufgabe nach dem Commit der laufenden Transaktion aus, ohne Transaktion sofort. Bei einem Rollback
     * läuft sie nicht. Ein früher verworfener Zwischenspeicher könnte sich sonst noch mit dem alten Stand füllen.
     */
    public static void ausfuehren(Runnable aufgabe) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            aufgabe.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                aufgabe.run();
            }
        });
    }

    /**
     * Führt die Aufgabe nur aus, wenn die laufende Transaktion zurückgerollt wird (z. B. eine schon geschriebene Datei
     * wieder löschen). Ohne Transaktion nie.
     */
    public static void beiRollback(Runnable aufgabe) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    aufgabe.run();
                }
            }
        });
    }
}
