package org.example.kalkulationsprogramm.service.einordnung;

import java.util.Optional;
import java.util.concurrent.Executor;

import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiTagesgrenze;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Prüft eine unklare, neu importierte Mail im Hintergrund mit der KI ({@link SpamKiPruefungAngefragt}
 * kommt nach dem Commit des Imports). Ablauf in einem eigenen kleinen Thread-Pool, damit der Import nie
 * wartet: KI eingeschaltet? Mail wartet noch? Tagesgrenze frei? Dann ein Aufruf ohne Transaktion, das
 * Ergebnis schreibt der Kern ({@link EinordnungService#uebernimmKiUrteil}). Ist etwas davon nicht der
 * Fall oder geht etwas schief, bleibt die Mail mit „Vielleicht Spam“ im Posteingang. Kein Wiederholen.
 * Im Log stehen nur die Mail-ID und das Ergebnis.
 */
@Slf4j
@Component
public class SpamKiNachpruefung {

    private final KiDienst kiDienst;
    private final KiTagesgrenze tagesgrenze;
    private final SpamKiPruefung pruefung;
    private final EinordnungService einordnung;
    private final Executor executor;

    public SpamKiNachpruefung(KiDienst kiDienst, KiTagesgrenze tagesgrenze, SpamKiPruefung pruefung,
            EinordnungService einordnung, @Qualifier("spamKiExecutor") Executor executor) {
        this.kiDienst = kiDienst;
        this.tagesgrenze = tagesgrenze;
        this.pruefung = pruefung;
        this.einordnung = einordnung;
        this.executor = executor;
    }

    @EventListener
    public void beiAnfrage(SpamKiPruefungAngefragt anfrage) {
        Long emailId = anfrage.emailId();
        if (emailId == null) {
            return;
        }
        try {
            executor.execute(() -> pruefe(emailId));
        } catch (TaskRejectedException e) {
            log.info("KI-Spam-Prüfung übersprungen (Warteschlange voll), Mail {}", emailId);
        }
    }

    void pruefe(Long emailId) {
        try {
            if (!kiDienst.verfuegbar(KiFunktion.SPAM_PRUEFUNG)) {
                return;
            }
            Optional<SpamKiPruefung.Daten> daten = einordnung.datenFuerKiPruefung(emailId);
            if (daten.isEmpty()) {
                return;
            }
            if (!tagesgrenze.reserviere(KiFunktion.SPAM_PRUEFUNG)) {
                log.info("KI-Spam-Prüfung: Tagesgrenze erreicht, Mail {} bleibt „Vielleicht Spam“", emailId);
                return;
            }
            Optional<SpamKiUrteil> urteil = pruefung.pruefe(daten.get());
            if (urteil.isEmpty()) {
                log.info("KI-Spam-Prüfung ohne Urteil, Mail {} bleibt „Vielleicht Spam“", emailId);
                return;
            }
            einordnung.uebernimmKiUrteil(emailId, urteil.get());
            log.info("KI-Spam-Prüfung Mail {}: {} (sicher={})", emailId, urteil.get().kategorie(),
                    urteil.get().sicher());
        } catch (PessimisticLockingFailureException e) {
            log.info("KI-Spam-Prüfung: Mail {} gerade gesperrt, Urteil verworfen", emailId);
        } catch (RuntimeException e) {
            log.warn("KI-Spam-Prüfung für Mail {} fehlgeschlagen: {}", emailId, e.getClass().getSimpleName());
        }
    }
}
