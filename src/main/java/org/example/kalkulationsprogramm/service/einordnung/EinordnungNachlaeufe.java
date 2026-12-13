package org.example.kalkulationsprogramm.service.einordnung;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongFunction;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Hintergrund-Läufe der Einordnung. Beide arbeiten seitenweise nach ID und je Mail in einer
 * eigenen Transaktion: ein Fehler bei einer Mail hält den Lauf nicht auf. Gelöscht wird nichts.
 * Jede Mail wird mit Zeilensperre gelesen ({@link EmailRepository#findByIdZumEinordnen}), damit ein
 * Nachlauf keine gleichzeitige Entscheidung von Hand überschreibt.
 *
 * <ul>
 *   <li>{@link #ordneOffeneEin()} – alle 10 Minuten: Mails ohne Kategorie (Bewertung beim Import
 *       gescheitert, Ausgangsmails aus dem ERP) werden nachträglich eingeordnet.</li>
 *   <li>{@link #urteileStillNachZweiMonaten()} – täglich 03:10: Mails, die zwei Monate unauffällig
 *       im Posteingang lagen, bekommen das stille Urteil „kein Spam“ (früher „HAM_IMPLICIT“).</li>
 * </ul>
 */
@Service
@Slf4j
public class EinordnungNachlaeufe {

    static final int SEITE = 100;
    static final int SEITE_URTEILE = 200;

    private final EmailRepository emails;
    private final EinordnungService kern;
    private final TransactionOperations transaktion;
    private final Clock clock;
    private final boolean aktiv;

    @Autowired
    public EinordnungNachlaeufe(EmailRepository emails, EinordnungService kern,
            PlatformTransactionManager transactionManager, Clock clock,
            @Value("${email.features.enabled:true}") boolean aktiv) {
        this(emails, kern, new TransactionTemplate(transactionManager), clock, aktiv);
    }

    EinordnungNachlaeufe(EmailRepository emails, EinordnungService kern, TransactionOperations transaktion,
            Clock clock, boolean aktiv) {
        this.emails = emails;
        this.kern = kern;
        this.transaktion = transaktion;
        this.clock = clock;
        this.aktiv = aktiv;
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT2M")
    public void ordneOffeneEin() {
        if (!aktiv) {
            return;
        }
        int bearbeitet = ordneOffeneEinJetzt();
        if (bearbeitet > 0) {
            log.info("[Einordnung] Nachlauf: {} Mails ohne Kategorie bearbeitet", bearbeitet);
        }
    }

    @Scheduled(cron = "0 10 3 * * *")
    public void urteileStillNachZweiMonaten() {
        if (!aktiv) {
            return;
        }
        int geurteilt = urteileStillNachZweiMonatenJetzt();
        if (geurteilt > 0) {
            log.info("[Einordnung] {} Posteingangs-Mails (über 2 Monate) still als „kein Spam“ beurteilt", geurteilt);
        }
    }

    /** Ein Durchgang über alle Mails ohne Kategorie. @return Zahl der fehlerfrei bearbeiteten Mails */
    int ordneOffeneEinJetzt() {
        Pageable seite = PageRequest.of(0, SEITE);
        return jedeMail(nachId -> emails.findIdsOhneEinordnung(nachId, seite),
                mail -> kern.ordneAutomatischEin(mail, ImportHinweise.KEINE));
    }

    /** Ein Durchgang für das stille Urteil. @return Zahl der fehlerfrei bearbeiteten Mails */
    int urteileStillNachZweiMonatenJetzt() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusMonths(2);
        Pageable seite = PageRequest.of(0, SEITE_URTEILE);
        return jedeMail(nachId -> emails.findIdsPosteingangOhneUrteilVor(cutoff, nachId, seite), kern::urteileStill);
    }

    private int jedeMail(LongFunction<List<Long>> naechsteIds, Consumer<Email> schritt) {
        int ok = 0;
        long nachId = 0L;
        List<Long> ids = naechsteIds.apply(nachId);
        while (!ids.isEmpty()) {
            for (Long id : ids) {
                if (bearbeite(id, schritt)) {
                    ok++;
                }
            }
            nachId = ids.get(ids.size() - 1);
            ids = naechsteIds.apply(nachId);
        }
        return ok;
    }

    private boolean bearbeite(Long id, Consumer<Email> schritt) {
        try {
            // Zeilensperre: eine gleichzeitige Entscheidung von Hand wird nicht überschrieben.
            transaktion.executeWithoutResult(status -> emails.findByIdZumEinordnen(id).ifPresent(schritt));
            return true;
        } catch (RuntimeException e) {
            log.warn("[Einordnung] Nachlauf für Mail {} fehlgeschlagen: {}", id, e.getClass().getSimpleName());
            return false;
        }
    }
}
