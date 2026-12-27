package org.example.kalkulationsprogramm.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class NachCommitTest {

    private final AtomicInteger gelaufen = new AtomicInteger();

    @AfterEach
    void aufraeumen() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void ohneTransaktionSofort() {
        NachCommit.ausfuehren(gelaufen::incrementAndGet);
        assertThat(gelaufen).hasValue(1);
    }

    @Test
    void inTransaktionErstNachDemCommitUndNieNachRollback() {
        TransactionSynchronizationManager.initSynchronization();
        NachCommit.ausfuehren(gelaufen::incrementAndGet);
        assertThat(gelaufen).hasValue(0);

        TransactionSynchronization aufgabe = TransactionSynchronizationManager.getSynchronizations().getFirst();
        aufgabe.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        assertThat(gelaufen).hasValue(0);
        aufgabe.afterCommit();
        assertThat(gelaufen).hasValue(1);
    }
}
