package org.example.kalkulationsprogramm.service.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.dto.Email.PostfachAbrufAntwort;
import org.example.kalkulationsprogramm.dto.Email.PostfachAbrufAntwort.Status;
import org.example.kalkulationsprogramm.service.EmailImportService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SimpleAsyncTaskExecutor;

/** Knopf „Synchronisieren“: Ergebnis, Fehler, ein gemeinsamer Lauf für alle, begrenztes Warten. */
class PostfachAbrufTest {

    private final EmailImportService abruf = mock(EmailImportService.class);

    private PostfachAbruf dienst(boolean eingeschaltet, Duration warten) {
        return new PostfachAbruf(abruf, new SimpleAsyncTaskExecutor(), eingeschaltet, warten);
    }

    private PostfachAbrufAntwort mitErgebnis(int postfaecher, int mitFehler) {
        when(abruf.rufeAb()).thenReturn(new EmailImportService.Abruf(postfaecher, mitFehler, 0));
        return dienst(true, Duration.ofSeconds(10)).jetzt();
    }

    @Test
    @DisplayName("Alle Postfächer abgerufen")
    void fertig() {
        PostfachAbrufAntwort antwort = mitErgebnis(2, 0);
        assertThat(antwort.status()).isEqualTo(Status.FERTIG);
        assertThat(antwort.meldung()).isEqualTo("Die Postfächer sind synchronisiert.");
    }

    @Test
    @DisplayName("Ein Postfach nicht erreichbar: Fehler mit Meldung, ohne das Postfach zu nennen")
    void fehler() {
        PostfachAbrufAntwort antwort = mitErgebnis(2, 1);
        assertThat(antwort.status()).isEqualTo(Status.FEHLER);
        assertThat(antwort.meldung()).isEqualTo(
                "1 von 2 Postfächern ließ sich nicht synchronisieren. Ein Admin sieht den Grund unter Einstellungen → E-Mail.");
    }

    @Test
    @DisplayName("Fehlermeldung in Einzahl und Mehrzahl")
    void fehlerEinzahlUndMehrzahl() {
        assertThat(mitErgebnis(3, 2).meldung()).isEqualTo(
                "2 von 3 Postfächern ließen sich nicht synchronisieren. Ein Admin sieht den Grund unter Einstellungen → E-Mail.");
        assertThat(mitErgebnis(1, 1).meldung()).isEqualTo(
                "Das Postfach ließ sich nicht synchronisieren. Ein Admin sieht den Grund unter Einstellungen → E-Mail.");
    }

    @Test
    @DisplayName("Kein Postfach eingerichtet")
    void keinPostfach() {
        assertThat(mitErgebnis(0, 0).status()).isEqualTo(Status.KEIN_POSTFACH);
    }

    @Test
    @DisplayName("Unerwarteter Fehler: verständliche Meldung, der nächste Klick startet neu")
    void unerwarteterFehler() {
        when(abruf.rufeAb()).thenThrow(new IllegalStateException("geheimer Text"))
                .thenReturn(new EmailImportService.Abruf(1, 0, 0));
        PostfachAbruf dienst = dienst(true, Duration.ofSeconds(10));

        PostfachAbrufAntwort antwort = dienst.jetzt();
        assertThat(antwort.status()).isEqualTo(Status.FEHLER);
        assertThat(antwort.meldung()).isEqualTo(
                "Die Synchronisierung hat nicht geklappt. Bitte versuch es gleich noch einmal.");
        assertThat(dienst.jetzt().status()).isEqualTo(Status.FERTIG);
    }

    @Test
    @DisplayName("Abruf ausgeschaltet (z. B. Prod-Kopie): kein Mail-Server wird gefragt")
    void ausgeschaltet() {
        PostfachAbrufAntwort antwort = dienst(false, Duration.ofSeconds(10)).jetzt();
        assertThat(antwort.status()).isEqualTo(Status.AUS);
        assertThat(antwort.meldung()).isEqualTo("Die E-Mail-Synchronisierung ist in diesem System ausgeschaltet.");
        verify(abruf, never()).rufeAb();
    }

    @Test
    @DisplayName("Dauert es zu lange, kommt LAEUFT; ein zweiter Klick startet keinen zweiten Lauf")
    void einGemeinsamerLauf() throws Exception {
        CountDownLatch weiter = new CountDownLatch(1);
        when(abruf.rufeAb()).thenAnswer(x -> {
            weiter.await(10, TimeUnit.SECONDS);
            return new EmailImportService.Abruf(1, 0, 0);
        });
        PostfachAbruf kurz = dienst(true, Duration.ofMillis(200));

        PostfachAbrufAntwort antwort = kurz.jetzt();
        assertThat(antwort.status()).isEqualTo(Status.LAEUFT);
        assertThat(antwort.meldung()).isEqualTo(
                "Die Synchronisierung dauert etwas länger und läuft im Hintergrund weiter.");
        CompletableFuture<PostfachAbrufAntwort> zweiter = CompletableFuture.supplyAsync(kurz::jetzt);
        assertThat(zweiter.get(5, TimeUnit.SECONDS).status()).isEqualTo(Status.LAEUFT);

        weiter.countDown();
        verify(abruf, times(1)).rufeAb();
    }
}
