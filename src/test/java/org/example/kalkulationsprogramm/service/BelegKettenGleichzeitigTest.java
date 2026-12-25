package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.service.beleg.BelegKettenNachlauf;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Nachlauf und Prüf-Fenster am selben Beleg: Es entsteht trotzdem nur ein Lieferanten-Dokument. */
class BelegKettenGleichzeitigTest extends BelegKettenTestBasis {

    @Autowired private BelegKettenNachlauf nachlauf;

    @Test
    void nachlaufWartetAufDasPruefFenster_undLegtKeinZweitesDokumentAn() throws Exception {
        Long lieferantId = lieferant("Muster GmbH");
        // Ohne Nummer, damit nicht die Doppel-Prüfung das zweite Dokument verhindert.
        Long belegId = rechnungsBeleg(b -> {
            b.setBelegNummer(null);
            b.setKiAnalyseStatus(BelegKiAnalyseStatus.DONE);
            b.setLieferant(lieferantenRepository.findById(lieferantId).orElseThrow());
        });
        CountDownLatch gespeichert = new CountDownLatch(1);
        CompletableFuture<Boolean> lauf = CompletableFuture.supplyAsync(() -> {
            try {
                assertThat(gespeichert.await(5, TimeUnit.SECONDS)).isTrue();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return nachlauf.laufe(belegId);
        });

        tx.executeWithoutResult(s -> {
            aendern(belegId, r -> r.setNotiz("geprüft"));
            gespeichert.countDown();
            // Zeit für den Nachlauf, bevor das Prüf-Fenster fertig speichert.
            try {
                Thread.sleep(400);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });

        assertThat(lauf.get(10, TimeUnit.SECONDS)).isTrue();
        assertThat(dokumentRepository.count()).isEqualTo(1);
    }
}
