package org.example.kalkulationsprogramm.service.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Ablage von PDFs in einem Ordner: UUID-Namen, nie außerhalb, Rollback räumt auf. */
class PdfOrdnerAblageTest {

    @TempDir Path ordner;

    private PdfOrdnerAblage ablage() {
        return new PdfOrdnerAblage(ordner.resolve("ablage"));
    }

    @Test
    void speichertUnterUuidNamenUndFindet() {
        PdfOrdnerAblage ablage = ablage();

        String name = ablage.speichereOderWirf("%PDF-1.7 Max".getBytes(StandardCharsets.UTF_8));

        assertThat(name).matches("[0-9a-f-]{36}\\.pdf");
        assertThat(ablage.finde(name)).contains(ordner.resolve("ablage").resolve(name).toAbsolutePath().normalize());
        assertThat(ablage.finde("gibt-es-nicht.pdf")).isEmpty();
    }

    @Test
    void findetUndLoeschtNieAusserhalb() throws Exception {
        Path fremd = Files.writeString(ordner.resolve("fremd.pdf"), "x");
        PdfOrdnerAblage ablage = ablage();
        ablage.speichereOderWirf(new byte[] {1});

        assertThat(ablage.finde("../fremd.pdf")).isEmpty();
        assertThat(ablage.finde(null)).isEmpty();
        assertThat(ablage.finde(" ")).isEmpty();
        assertThat(ablage.finde(".")).isEmpty();
        ablage.loesche("../fremd.pdf");
        ablage.loesche(null);
        assertThat(fremd).exists();
    }

    @Test
    void neueDateiVerschwindetBeimRollbackUndBleibtBeimCommit() {
        PdfOrdnerAblage ablage = ablage();
        TransactionSynchronizationManager.initSynchronization();
        try {
            String zurueck = ablage.speichereBisZumRollback(new byte[] {1});
            assertThat(ablage.finde(zurueck)).isPresent();
            schliesse(TransactionSynchronization.STATUS_ROLLED_BACK);
            assertThat(ablage.finde(zurueck)).isEmpty();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.initSynchronization();
        try {
            String bleibt = ablage.speichereBisZumRollback(new byte[] {2});
            schliesse(TransactionSynchronization.STATUS_COMMITTED);
            assertThat(ablage.finde(bleibt)).isPresent();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        assertThat(ablage.speichereBisZumRollback(new byte[] {3})).endsWith(".pdf");
    }

    private static void schliesse(int status) {
        for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
            s.afterCompletion(status);
        }
    }
}
