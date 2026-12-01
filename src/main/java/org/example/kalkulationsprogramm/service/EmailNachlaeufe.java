package org.example.kalkulationsprogramm.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.dto.Email.RebuildEmailThreadsResultDto;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.util.EmailThreadTeilnehmer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Nachläufe über bereits gespeicherte Mails: Thread-Verknüpfungen nachziehen bzw. bereinigen,
 * Steuerberater-Dokumente nachträglich erkennen und kodierte Anhang-Namen lesbar machen. Jeder
 * Lauf ist eine eigene Transaktion und idempotent. Die Thread-Regeln kommen aus
 * {@link EmailThreadZuordnung}, wie beim Import. Nachläufe rufen nie die KI auf.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailNachlaeufe {

    private final EmailRepository emailRepository;
    private final EmailAttachmentRepository attachmentRepository;
    private final SteuerberaterEmailProcessingService steuerberaterEmailProcessingService;
    private final EmailThreadZuordnung threadZuordnung;

    /**
     * Backfill: Prüft ALLE existierenden E-Mails auf Steuerberater-Dokumente (Lohnabrechnungen, BWAs).
     * Nutzt die idempotent implementierte Prozessierung (vermeidet Duplikate).
     */
    @Transactional
    public int backfillSteuerberaterEmails() {
        log.info("[Backfill] Starte Steuerberater-Dokumente Scan...");
        int processed = 0;
        List<Email> allEmails = emailRepository.findAll();

        for (Email email : allEmails) {
            // Nur eingehende Emails prüfen. Auch schon zugeordnete: vielleicht werden neue
            // Dokumenttypen erkannt. Der Service prüft Duplikate bzgl. Attachments selbst.
            if (email.getDirection() != EmailDirection.IN) {
                continue;
            }
            try {
                // Nachlauf über alte Mails: BWAs nur lokal lesen, nie per KI.
                boolean result = steuerberaterEmailProcessingService.processSteuerberaterEmail(email, false);
                if (result) {
                    processed++;
                }
            } catch (Exception e) {
                log.error("[Backfill] Fehler bei Email {}: {}", email.getId(), e.getMessage());
            }
        }
        log.info("[Backfill] {} E-Mails als Steuerberater-Emails verifiziert/verarbeitet", processed);
        return processed;
    }

    /**
     * Backfill beim Serverstart: Verknüpft bestehende Emails ohne Parent nachträglich mit
     * ihrer Original-Mail. Basiert auf Subject-Pattern-Matching (AW:/RE:/FWD:) plus
     * Teilnehmer-Prüfung und erbt die Zuordnung (Projekt/Anfrage/Lieferant) vom Parent.
     * Löst bewusst keine bestehenden Verknüpfungen – das geht nur über
     * {@link #bereinigeThreadVerknuepfungen(boolean)} (Admin-Endpunkt).
     *
     * @return Anzahl der verknüpften Emails
     */
    @Transactional
    public int backfillParentEmails() {
        log.info("[Backfill] Starte Parent-Email Backfill...");
        RebuildEmailThreadsResultDto ergebnis = fuehreThreadBackfillAus(false, true);
        log.info("[Backfill] {} Emails mit Parent verknüpft", ergebnis.getRelinked());
        return ergebnis.getRelinked();
    }

    /**
     * Admin-Bereinigung: löst offensichtliche Fehlverknüpfungen aus reinem Betreff-Vergleich
     * (siehe {@link EmailThreadTeilnehmer#darfGeloestWerden}) und verknüpft danach neu.
     *
     * @param probelauf {@code true}: nur zählen, nichts speichern
     */
    @Transactional
    public RebuildEmailThreadsResultDto bereinigeThreadVerknuepfungen(boolean probelauf) {
        RebuildEmailThreadsResultDto ergebnis = fuehreThreadBackfillAus(true, !probelauf);
        log.info("[Backfill] Thread-Bereinigung{}: {} Mails geprüft, {} Verknüpfungen gelöst, {} neu verknüpft",
                probelauf ? " (Probelauf)" : "", ergebnis.getProcessed(), ergebnis.getCleared(), ergebnis.getRelinked());
        return ergebnis;
    }

    /**
     * Backfill: Dekodiert alle EmailAttachment-Einträge in der DB, deren
     * originalFilename noch MIME encoded-word Strings enthält (=?...?=).
     *
     * @return Anzahl der aktualisierten Datensätze
     */
    @Transactional
    public int backfillAttachmentFilenames() {
        List<EmailAttachment> all = attachmentRepository.findAll();
        int updated = 0;
        for (EmailAttachment att : all) {
            String raw = att.getOriginalFilename();
            if (raw != null && raw.contains("=?")) {
                String decoded = EmailAnhangSpeicher.decodeFilename(raw);
                if (!decoded.equals(raw)) {
                    att.setOriginalFilename(decoded);
                    attachmentRepository.save(att);
                    updated++;
                    log.debug("Backfill: '{}' → '{}'", raw, decoded);
                }
            }
        }
        log.info("Backfill attachment filenames: {} von {} Einträgen aktualisiert", updated, all.size());
        return updated;
    }

    /**
     * Plant alle Änderungen zuerst (Mail → neuer Parent bzw. {@code null}) und wendet sie
     * nur bei {@code anwenden} an. So liefert ein Probelauf exakt dieselben Zahlen wie der
     * echte Lauf, ohne eine Entity anzufassen.
     */
    private RebuildEmailThreadsResultDto fuehreThreadBackfillAus(boolean falscheLoesen, boolean anwenden) {
        List<Email> allEmails = emailRepository.findAll();
        Set<String> eigeneAdressen = threadZuordnung.eigeneAdressen();
        Map<Email, Email> plan = new IdentityHashMap<>();
        int geloest = falscheLoesen ? planeLoesungFalscherVerknuepfungen(allEmails, eigeneAdressen, plan) : 0;

        // Index nach normalisiertem Subject (ohne AW:/RE:/FWD: Prefix).
        // Mails mit leerem Normalisat (z. B. Subject "RE:" allein) NICHT in den
        // Index aufnehmen — sonst wuerden zwei voellig unverbundene Mails
        // ohne echtes Subject faelschlich denselben Thread bilden.
        Map<String, List<Email>> byNormalizedSubject = new HashMap<>();
        for (Email email : allEmails) {
            String normalized = EmailThreadZuordnung.normalizeSubject(email.getSubject());
            if (normalized.isBlank()) {
                continue;
            }
            byNormalizedSubject.computeIfAbsent(normalized, k -> new ArrayList<>()).add(email);
        }

        int verknuepft = 0;
        for (Email email : allEmails) {
            Email aktuellerParent = plan.containsKey(email) ? plan.get(email) : email.getParentEmail();
            if (aktuellerParent != null || email.getSubject() == null
                    || !EmailThreadZuordnung.isReplyOrForward(email.getSubject())) {
                continue;
            }
            String normalized = EmailThreadZuordnung.normalizeSubject(email.getSubject());
            List<Email> candidates = normalized.isBlank() ? null : byNormalizedSubject.get(normalized);
            if (candidates == null || candidates.size() < 2) {
                continue;
            }
            Email bestParent = juengstesOriginalDavor(email, candidates, eigeneAdressen);
            if (bestParent != null) {
                plan.put(email, bestParent);
                verknuepft++;
            }
        }

        if (anwenden) {
            plan.forEach(this::setzeParent);
        }
        return new RebuildEmailThreadsResultDto(allEmails.size(), verknuepft, geloest);
    }

    /** Die neuste passende Mail vor dieser, mit gemeinsamem Teilnehmer; sonst {@code null}. */
    private static Email juengstesOriginalDavor(Email email, List<Email> candidates, Set<String> eigeneAdressen) {
        Email bestParent = null;
        for (Email candidate : candidates) {
            if (candidate == email || candidate.getId().equals(email.getId())) {
                continue;
            }
            if (candidate.getSentAt() != null && email.getSentAt() != null
                    && candidate.getSentAt().isBefore(email.getSentAt())
                    && EmailThreadTeilnehmer.gehoertZumGespraech(email, candidate, eigeneAdressen)
                    && (bestParent == null || candidate.getSentAt().isAfter(bestParent.getSentAt()))) {
                bestParent = candidate;
            }
        }
        return bestParent;
    }

    private static int planeLoesungFalscherVerknuepfungen(List<Email> emails, Set<String> eigeneAdressen,
            Map<Email, Email> plan) {
        int geloest = 0;
        for (Email email : emails) {
            Email parent = email.getParentEmail();
            if (parent == null) {
                continue;
            }
            String betreff = EmailThreadZuordnung.normalizeSubject(email.getSubject());
            if (betreff.isBlank() || !betreff.equals(EmailThreadZuordnung.normalizeSubject(parent.getSubject()))) {
                continue;
            }
            if (EmailThreadTeilnehmer.darfGeloestWerden(email, parent, eigeneAdressen)) {
                plan.put(email, null);
                geloest++;
            }
        }
        return geloest;
    }

    /**
     * Setzt (oder löst bei {@code null}) den Parent. Beim Verknüpfen wird die Zuordnung
     * übernommen, falls die Mail noch keine hat; beim Lösen bleibt sie unangetastet – die hat
     * der Nutzer womöglich bewusst gesetzt.
     */
    private void setzeParent(Email email, Email neuerParent) {
        Email alterParent = email.getParentEmail();
        if (alterParent != null && alterParent.getReplies() != null) {
            alterParent.getReplies().remove(email);
        }
        email.setParentEmail(neuerParent);
        if (neuerParent != null && email.getZuordnungTyp() == EmailZuordnungTyp.KEINE) {
            if (neuerParent.getProjekt() != null) {
                email.assignToProjekt(neuerParent.getProjekt());
            } else if (neuerParent.getAnfrage() != null) {
                email.assignToAnfrage(neuerParent.getAnfrage());
            } else if (neuerParent.getLieferant() != null) {
                email.assignToLieferant(neuerParent.getLieferant());
            }
        }
        emailRepository.save(email);
    }
}
