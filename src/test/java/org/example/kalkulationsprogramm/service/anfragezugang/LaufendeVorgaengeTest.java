package org.example.kalkulationsprogramm.service.anfragezugang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class LaufendeVorgaengeTest {

    private static final RuntimeException KONFLIKT = new IllegalStateException("läuft schon");

    private final LaufendeVorgaenge<String> vorgaenge = new LaufendeVorgaenge<>(() -> KONFLIKT);

    @Test
    void zweiterAufrufWaehrendDesErstenBekommtDessenErgebnis() throws Exception {
        CountDownLatch laeuft = new CountDownLatch(1);
        CountDownLatch weiter = new CountDownLatch(1);
        AtomicInteger laeufe = new AtomicInteger();
        var erster = CompletableFuture.supplyAsync(() -> vorgaenge.einmal("a", "freigeben", () -> {
            laeufe.incrementAndGet();
            laeuft.countDown();
            warte(weiter);
            return "fertig";
        }));
        assertThat(laeuft.await(5, TimeUnit.SECONDS)).isTrue();
        var zweiter = new CompletableFuture<String>();
        Thread klick = Thread.ofVirtual().start(() -> zweiter.complete(vorgaenge.einmal("a", "freigeben", () -> {
            laeufe.incrementAndGet();
            return "doppelt";
        })));
        while (klick.getState() != Thread.State.WAITING) {
            Thread.sleep(5);
        }

        weiter.countDown();

        assertThat(erster.get(5, TimeUnit.SECONDS)).isEqualTo("fertig");
        assertThat(zweiter.get(5, TimeUnit.SECONDS)).isEqualTo("fertig");
        assertThat(laeufe).hasValue(1);
    }

    @Test
    void nacheinanderUndBeiAnderemSchluesselLaeuftJederSelbst() {
        assertThat(vorgaenge.einmal("a", "freigeben", () -> "1")).isEqualTo("1");
        assertThat(vorgaenge.einmal("a", "freigeben", () -> vorgaenge.einmal("b", "freigeben", () -> "2"))).isEqualTo("2");
    }

    @Test
    void fehlerKommtUnveraendertAnUndBlockiertNichts() {
        IllegalStateException fehler = new IllegalStateException("kaputt");

        assertThatThrownBy(() -> vorgaenge.einmal("a", "freigeben", () -> { throw fehler; })).isSameAs(fehler);
        assertThat(vorgaenge.einmal("a", "freigeben", () -> "geht wieder")).isEqualTo("geht wieder");
    }

    @Test
    void andereArtMitDemselbenSchluesselIstEinKonflikt() {
        AtomicInteger laeufe = new AtomicInteger();

        String ergebnis = vorgaenge.einmal("a", "freigeben", () -> {
            assertThatThrownBy(() -> vorgaenge.einmal("a", "entziehen", () -> "Lauf " + laeufe.incrementAndGet()))
                    .isSameAs(KONFLIKT);
            return "fertig";
        });

        assertThat(ergebnis).isEqualTo("fertig");
        assertThat(laeufe).hasValue(0);
        assertThat(vorgaenge.einmal("a", "entziehen", () -> "geht wieder")).isEqualTo("geht wieder");
    }

    @Test
    void hintergrundarbeitLaeuftNurWennNichtsAnderesLaeuftUndSperrtSolange() {
        AtomicInteger laeufe = new AtomicInteger();
        vorgaenge.einmal("a", "freigeben", () -> {
            assertThat(vorgaenge.wennFrei("a", laeufe::incrementAndGet)).isFalse();
            return "fertig";
        });

        assertThat(vorgaenge.wennFrei("a", () -> {
            laeufe.incrementAndGet();
            assertThat(vorgaenge.wennFrei("a", laeufe::incrementAndGet)).isFalse();
            assertThatThrownBy(() -> vorgaenge.einmal("a", "entziehen", () -> "x")).isSameAs(KONFLIKT);
        })).isTrue();
        assertThat(laeufe).hasValue(1);
        assertThatThrownBy(() -> vorgaenge.wennFrei("a", () -> { throw KONFLIKT; })).isSameAs(KONFLIKT);
        assertThat(vorgaenge.einmal("a", "entziehen", () -> "wieder frei")).isEqualTo("wieder frei");
    }

    private static void warte(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Zeit abgelaufen");
            }
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
