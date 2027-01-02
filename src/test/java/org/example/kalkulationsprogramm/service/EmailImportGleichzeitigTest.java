package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.example.kalkulationsprogramm.service.mail.PostfachZugangService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Automatischer Abruf und Knopf „E-Mails abrufen“ dürfen nie gleichzeitig dieselben Postfächer lesen. */
class EmailImportGleichzeitigTest {

    private final PostfachZugangService zugaenge = mock(PostfachZugangService.class);
    private final CountDownLatch ersterDrin = new CountDownLatch(1);
    private final CountDownLatch weiter = new CountDownLatch(1);
    private final AtomicInteger aufrufe = new AtomicInteger();
    private EmailImportService service;

    @BeforeEach
    void vorbereiten() {
        service = new EmailImportService(null, null, null, null, null, mock(SystemSettingsService.class), null,
                null, null, zugaenge, null, null, null, null, null, null);
        ReflectionTestUtils.setField(service, "emailFeaturesEnabled", true);
        when(zugaenge.abrufbarePostfaecher()).thenAnswer(x -> {
            if (aufrufe.incrementAndGet() == 1) {
                ersterDrin.countDown();
                weiter.await(10, TimeUnit.SECONDS);
            }
            return List.of();
        });
    }

    @Test
    @DisplayName("Ein zweiter Abruf wartet, bis der erste fertig ist")
    void zweiterWartet() throws Exception {
        CompletableFuture<Integer> erster = CompletableFuture.supplyAsync(service::doImport);
        assertThat(ersterDrin.await(10, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Integer> zweiter = CompletableFuture.supplyAsync(service::doImport);

        Thread.sleep(200);
        assertThat(aufrufe).hasValue(1);

        weiter.countDown();
        erster.get(10, TimeUnit.SECONDS);
        zweiter.get(10, TimeUnit.SECONDS);
        assertThat(aufrufe).hasValue(2);
    }

    @Test
    @DisplayName("Der automatische Abruf setzt aus, solange schon einer läuft")
    void automatikSetztAus() throws Exception {
        CompletableFuture<Integer> erster = CompletableFuture.supplyAsync(service::doImport);
        assertThat(ersterDrin.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture.runAsync(service::importNewEmails).get(5, TimeUnit.SECONDS);
        assertThat(aufrufe).hasValue(1);

        weiter.countDown();
        erster.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Admin-Aufruf /api/emails/import wartet nicht, wenn schon ein Abruf läuft")
    void adminAufrufWartetNicht() throws Exception {
        CompletableFuture<Integer> erster = CompletableFuture.supplyAsync(service::doImport);
        assertThat(ersterDrin.await(10, TimeUnit.SECONDS)).isTrue();
        try {
            assertThat(CompletableFuture.supplyAsync(service::triggerImport).get(3, TimeUnit.SECONDS)).isZero();
            assertThat(aufrufe).hasValue(1);
        } finally {
            weiter.countDown();
        }
        erster.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Admin-Aufruf /api/emails/import fragt bei abgeschalteter E-Mail-Funktion keinen Mail-Server")
    void adminAufrufAusgeschaltet() {
        weiter.countDown();
        ReflectionTestUtils.setField(service, "emailFeaturesEnabled", false);

        assertThat(service.triggerImport()).isZero();
        assertThat(aufrufe).hasValue(0);
    }
}
