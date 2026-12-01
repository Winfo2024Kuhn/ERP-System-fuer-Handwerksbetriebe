package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailCleanupService {

    @Value("${email.features.enabled:true}")
    private boolean emailFeaturesEnabled;

    private final EmailRepository emailRepository;
    private final EmailServerLoeschung emailServerLoeschung;
    private final SpamBayesService spamBayesService;

    /**
     * Bereinigt Papierkorb, Spam und Newsletter: Löscht Elemente, die älter als 30
     * Tage sind – außer Mails, die einem Projekt, einer Anfrage oder einem Lieferanten
     * zugeordnet sind.
     * Läuft täglich um 03:00 Uhr.
     */
    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupEmails() {
        if (!emailFeaturesEnabled) {
            return;
        }
        log.info("Starte Email-Bereinigung (Trash/Spam/Newsletter > 30 Tage)...");

        LocalDateTime retentionLimit = LocalDateTime.now().minusDays(30);
        int deletedCount = 0;
        int errorCount = 0;

        // 1. PAPIERKORB (Basis: DeletedAt) - Zugeordnete Emails NICHT löschen!
        // Eine versehentlich weggeworfene Projekt-Mail soll nicht nach 30 Tagen unbemerkt
        // verschwinden; sie bleibt im Papierkorb, bis jemand sie selbst endgültig löscht.
        List<Email> trashEmails = emailRepository.findByDeletedAtIsNotNullOrderByDeletedAtDesc();
        for (Email email : trashEmails) {
            if (istZugeordnet(email)) {
                log.debug("Email-Cleanup übersprungen (zugeordnet, im Papierkorb): id={}", email.getId());
                continue;
            }
            if (email.getDeletedAt().isBefore(retentionLimit)) {
                // Emails mit hoher Spam-Wahrscheinlichkeit (>= 85%) vor dem Löschen als Spam klassifizieren
                // damit sie als Trainingsdaten für den Filter dienen
                if (email.getSpamScore() >= 85 && !email.isSpam()) {
                    email.setSpam(true);
                    emailRepository.save(email);
                    log.debug("[EmailCleanup] Email {} mit spamScore={} vor Löschung als Spam klassifiziert",
                            email.getId(), email.getSpamScore());
                }
                if (deleteEmail(email))
                    deletedCount++;
                else
                    errorCount++;
            }
        }

        // 2. SPAM (Basis: SentAt) - Zugeordnete Emails NICHT löschen!
        List<Email> spamEmails = emailRepository.findSpam();
        for (Email email : spamEmails) {
            // Zugeordnete Emails überspringen
            if (istZugeordnet(email)) {
                log.debug("Email-Cleanup übersprungen (zugeordnet): id={}", email.getId());
                continue;
            }
            if (email.getSentAt() != null && email.getSentAt().isBefore(retentionLimit)) {
                if (deleteEmail(email))
                    deletedCount++;
                else
                    errorCount++;
            }
        }

        // 3. NEWSLETTER (Basis: SentAt) - Zugeordnete Emails NICHT löschen!
        List<Email> newsletters = emailRepository.findNewsletter();
        for (Email email : newsletters) {
            // Zugeordnete Emails überspringen
            if (istZugeordnet(email)) {
                log.debug("Email-Cleanup übersprungen (zugeordnet): id={}", email.getId());
                continue;
            }
            if (email.getSentAt() != null && email.getSentAt().isBefore(retentionLimit)) {
                if (deleteEmail(email))
                    deletedCount++;
                else
                    errorCount++;
            }
        }

        log.info("Email-Bereinigung abgeschlossen. Gelöscht: {}, Fehler: {}", deletedCount, errorCount);
    }

    /**
     * Implizites Ham-Training: Emails die mindestens 2 Monate im Posteingang geblieben sind
     * ohne als Spam markiert zu werden, werden einmalig als Ham trainiert.
     * Läuft täglich um 03:10 Uhr (nach dem Cleanup-Job).
     */
    @Scheduled(cron = "0 10 3 * * *")
    @Transactional
    public void trainImplicitHam() {
        if (!emailFeaturesEnabled) {
            return;
        }
        if (!spamBayesService.isModelReady()) {
            log.debug("[ImplizitHAM] Modell noch nicht bereit, implizites Training übersprungen");
            return;
        }

        LocalDateTime cutoff = LocalDateTime.now().minusMonths(2);
        List<Email> candidates = emailRepository.findLongLivedInboxEmailsWithoutVerdict(cutoff);

        if (candidates.isEmpty()) {
            return;
        }

        int trained = 0;
        for (Email email : candidates) {
            try {
                spamBayesService.train(email, false);
                email.setUserSpamVerdict("HAM_IMPLICIT");
                trained++;
            } catch (Exception e) {
                log.warn("[ImplizitHAM] Fehler beim Training für Email {}: {}", email.getId(), e.getMessage());
            }
        }
        emailRepository.saveAll(candidates);
        log.info("[ImplizitHAM] {} Posteingang-Emails (>2 Monate) implizit als Ham trainiert", trained);
    }

    /** Projekt, Anfrage oder Lieferant: solche Mails löscht der Aufräumlauf nie von selbst. */
    private static boolean istZugeordnet(Email email) {
        return email.getLieferant() != null || email.getProjekt() != null || email.getAnfrage() != null;
    }

    private boolean deleteEmail(Email email) {
        try {
            // 1. Vom Server löschen
            emailServerLoeschung.deleteEmailFromServer(email);

            // 2. Kind-Emails (Replies) von diesem Parent lösen, um FK-Constraint zu vermeiden.
            //    Bulk-UPDATE statt managed Collection: vermeidet ObjectDeletedException, wenn
            //    Replies in derselben Transaktion bereits gelöscht wurden (Lazy-Collection
            //    haelt sonst stale Referenzen, saveAll wuerde sie via merge wiederbeleben).
            if (email.getId() != null) {
                emailRepository.detachRepliesFromParent(email.getId());
                emailRepository.flush();
            }

            // 3. Aus DB löschen
            emailRepository.delete(email);
            return true;
        } catch (Exception e) {
            log.error("Fehler beim Löschen von Email {}: {}", email.getId(), e.getMessage());
            return false;
        }
    }
}
