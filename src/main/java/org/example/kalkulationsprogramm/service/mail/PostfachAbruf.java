package org.example.kalkulationsprogramm.service.mail;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.example.kalkulationsprogramm.dto.Email.PostfachAbrufAntwort;
import org.example.kalkulationsprogramm.service.EmailImportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/**
 * „Synchronisieren“ im Posteingang: fragt die Mail-Server sofort, statt auf den automatischen Abruf zu
 * warten. Klicken mehrere gleichzeitig, teilen sie sich einen Lauf: Wer
 * während eines laufenden Laufs klickt, bekommt dessen Ergebnis. Gewartet wird höchstens
 * {@link #WARTEN}; dauert es länger, läuft der Abruf im Hintergrund weiter. Beim Warten ist keine
 * Datenbank-Verbindung belegt.
 */
@Slf4j
@Service
public class PostfachAbruf {

    private static final Duration WARTEN = Duration.ofSeconds(25);

    private final EmailImportService emailImportService;
    private final TaskExecutor executor;
    private final boolean eingeschaltet;
    private final Duration warten;

    private CompletableFuture<EmailImportService.Abruf> laufend;

    @Autowired
    public PostfachAbruf(EmailImportService emailImportService,
            @Qualifier("emailTaskExecutor") TaskExecutor executor,
            @Value("${email.features.enabled:true}") boolean eingeschaltet) {
        this(emailImportService, executor, eingeschaltet, WARTEN);
    }

    PostfachAbruf(EmailImportService emailImportService, TaskExecutor executor, boolean eingeschaltet,
            Duration warten) {
        this.emailImportService = emailImportService;
        this.executor = executor;
        this.eingeschaltet = eingeschaltet;
        this.warten = warten;
    }

    public PostfachAbrufAntwort jetzt() {
        if (!eingeschaltet) {
            return PostfachAbrufAntwort.aus();
        }
        try {
            return antwort(gemeinsamerLauf().get(warten.toMillis(), TimeUnit.MILLISECONDS));
        } catch (TimeoutException e) {
            return PostfachAbrufAntwort.laeuft();
        } catch (ExecutionException e) {
            log.error("[PostfachAbruf] Abruf auf Knopfdruck fehlgeschlagen: {}",
                    e.getCause().getClass().getSimpleName());
            return PostfachAbrufAntwort.abgebrochen();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PostfachAbrufAntwort.laeuft();
        }
    }

    private synchronized CompletableFuture<EmailImportService.Abruf> gemeinsamerLauf() {
        if (laufend == null || laufend.isDone()) {
            laufend = CompletableFuture.supplyAsync(emailImportService::rufeAb, executor);
        }
        return laufend;
    }

    private static PostfachAbrufAntwort antwort(EmailImportService.Abruf abruf) {
        if (abruf.postfaecher() == 0) {
            return PostfachAbrufAntwort.keinPostfach();
        }
        return abruf.mitFehler() == 0 ? PostfachAbrufAntwort.fertig()
                : PostfachAbrufAntwort.fehler(abruf.mitFehler(), abruf.postfaecher());
    }
}
