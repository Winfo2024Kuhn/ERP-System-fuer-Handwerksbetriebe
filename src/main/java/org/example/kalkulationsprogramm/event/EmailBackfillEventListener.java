package org.example.kalkulationsprogramm.event;

import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.LieferantEmailResolver;
import org.example.kalkulationsprogramm.service.LieferantEmailResolver.Reichweite;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Listener für EmailAddressChangedEvent.
 * Führt asynchron Backfill-Operationen durch, um historische E-Mails
 * rückwirkend zuzuordnen.
 *
 * <p><b>Lieferanten:</b> Ausgelöst von neuen Adressen des Lieferanten selbst und seiner Ansprechpartner.
 * Wie weit eine Adresse reicht, entscheidet allein der {@link LieferantEmailResolver}
 * ({@link LieferantEmailResolver#reichweite}): eigene Firmen-Domain → alle unzugeordneten Mails der
 * Domain; Freemail oder Domain mehrerer Lieferanten → nur Mails genau dieser Adresse; mehrdeutige
 * Adresse → nichts. Vorher lädt der Listener die Mail-Zuordnung selbst neu: Er läuft asynchron nach
 * dem Commit und sieht damit die neue Adresse sicher, egal in welcher Reihenfolge andere
 * Nach-Commit-Aufgaben laufen.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EmailBackfillEventListener {

    private final KundeRepository kundeRepository;
    private final LieferantenRepository lieferantenRepository;
    private final AnfrageRepository anfrageRepository;
    private final ProjektRepository projektRepository;
    private final EmailRepository emailRepository;
    private final org.example.kalkulationsprogramm.service.EmailAttachmentProcessingService emailAttachmentProcessingService;
    private final org.example.kalkulationsprogramm.service.EmailAutoAssignmentService emailAutoAssignmentService;
    private final LieferantEmailResolver lieferantEmailResolver;

    @Async("emailTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    // KEIN @Transactional - jeder saveAndFlush committet sofort in eigener
    // Mini-Transaktion
    public void handleEmailAddressChanged(EmailAddressChangedEvent event) {
        if (event.getNewAddresses() == null || event.getNewAddresses().isEmpty()) {
            log.debug("[EmailBackfill] Keine neuen Adressen für {} ID={}",
                    event.getEntityType(), event.getEntityId());
            return;
        }

        log.info("[EmailBackfill] Starte Backfill für {} ID={} mit {} neuen Adressen",
                event.getEntityType(), event.getEntityId(), event.getNewAddresses().size());

        try {
            int count = switch (event.getEntityType()) {
                case KUNDE -> handleKundeBackfill(event);
                case LIEFERANT -> handleLieferantBackfill(event);
                case ANFRAGE -> handleAnfrageBackfill(event);
                case PROJEKT -> handleProjektBackfill(event);
                // Steuerberater: nur der Spam-Schutz (KontaktSchutz), kein Backfill
                case ANGEBOT, STEUERBERATER -> 0;
            };

            log.info("[EmailBackfill] {} ID={}: {} E-Mails rückwirkend zugeordnet",
                    event.getEntityType(), event.getEntityId(), count);
        } catch (Exception e) {
            log.error("[EmailBackfill] Fehler bei {} ID={}: {}",
                    event.getEntityType(), event.getEntityId(), e.getMessage(), e);
        }
    }

    private int handleKundeBackfill(EmailAddressChangedEvent event) {
        Kunde kunde = kundeRepository.findById(event.getEntityId()).orElse(null);
        if (kunde == null) {
            return 0;
        }

        int count = 0;
        // For each new email address, find unassigned emails from/to that address
        for (String address : event.getNewAddresses()) {
            // Find unassigned emails involving this address
            List<Email> candidates = emailRepository.findUnassignedByAddress(address);
            for (Email email : candidates) {
                // Try to assign this email to any of the customer's projects or offers
                if (tryAssignToKundeContext(email, kunde)) {
                    count++;
                }
            }
        }
        return count;
    }

    private boolean tryAssignToKundeContext(Email email, Kunde kunde) {
        // 1. Get all projects and offers of this customer
        List<Projekt> projekte = projektRepository.findByKundenId_Id(kunde.getId());
        List<Anfrage> anfragen = anfrageRepository.findByKundeId(kunde.getId());

        int total = projekte.size() + anfragen.size();

        // 2. If exactly one active project/offer, assign directly (strong heuristic)
        if (total == 1) {
            if (!projekte.isEmpty()) {
                email.assignToProjekt(projekte.getFirst());
                log.info("[EmailBackfill] Auto-assigned email {} to single project {} of customer {}",
                        email.getId(), projekte.getFirst().getId(), kunde.getId());
            } else {
                email.assignToAnfrage(anfragen.getFirst());
                log.info("[EmailBackfill] Auto-assigned email {} to single offer {} of customer {}",
                        email.getId(), anfragen.getFirst().getId(), kunde.getId());
            }
            emailRepository.save(email);
            return true;
        }

        // 3. Keyword matching
        return emailAutoAssignmentService.tryAssignByKeywords(email, projekte, anfragen);
    }

    private int handleLieferantBackfill(EmailAddressChangedEvent event) {
        Lieferanten lieferant = lieferantenRepository.findById(event.getEntityId()).orElse(null);
        if (lieferant == null) {
            log.warn("[EmailBackfill] Lieferant ID={} nicht gefunden", event.getEntityId());
            return 0;
        }

        // Erst neu laden, dann prüfen: Die neue Adresse ist committet, der Zwischenspeicher evtl. noch nicht.
        lieferantEmailResolver.refresh();

        int count = 0;
        int attachmentErrors = 0;
        for (String address : event.getNewAddresses()) {
            Reichweite reichweite = lieferantEmailResolver.reichweite(address, lieferant.getId());
            if (reichweite == Reichweite.KEINE) {
                // Ohne Adresse im Log (DSGVO); mehrdeutig oder ungültig
                log.info("[EmailBackfill] Lieferant ID={}: Adresse nicht eindeutig, keine rückwirkende Zuordnung",
                        event.getEntityId());
                continue;
            }
            boolean ganzeDomain = reichweite == Reichweite.DOMAIN;
            String domain = extractDomain(address);
            if (ganzeDomain) {
                log.info("[EmailBackfill] Lieferant ID={}: Prüfe Domain '{}'", event.getEntityId(), domain);
            } else {
                // Freemail oder geteilte Domain: nur genau diese Adresse (Issue #266), nicht ins Log schreiben
                log.info("[EmailBackfill] Lieferant ID={}: Prüfe nur die genaue Adresse", event.getEntityId());
            }

            // 1. Unzugeordnete Mails der Domain bzw. genau dieser Adresse
            List<Email> emails = ganzeDomain
                    ? emailRepository.findUnassignedByDomain(domain)
                    : emailRepository.findUnassignedEingangVonAdresse(address);
            log.info("[EmailBackfill] Gefunden: {} unzugeordnete Emails", emails.size());
            Lauf lauf = ordneZuUndLiesAnhaenge(lieferant, emails);
            count += lauf.zugeordnet();
            attachmentErrors += lauf.anhangFehler();

            // 2. Auch bereits als Anfrage markierte Mails derselben Reichweite zurücksetzen
            entferneAnfrageVerdacht(lieferant, ganzeDomain
                    ? emailRepository.findInquiriesByDomain(domain)
                    : emailRepository.findInquiriesVonAdresse(address));
        }

        // 3. Bereits zugeordnete Mails, deren PDF-Anhänge noch nicht eingelesen sind (z. B. zugeordnet,
        // bevor die Adresse bekannt war)
        Lauf nachgeholt = liesOffeneAnhaengeEin(event.getEntityId());
        int alreadyProcessed = nachgeholt.zugeordnet();
        attachmentErrors += nachgeholt.anhangFehler();

        if (alreadyProcessed > 0) {
            log.info("[EmailBackfill] {} Dokumente aus bereits zugeordneten Emails erstellt", alreadyProcessed);
        }

        if (attachmentErrors > 0) {
            log.warn("[EmailBackfill] Lieferant {}: {} E-Mails hatten Fehler bei Anhang-Verarbeitung",
                    event.getEntityId(), attachmentErrors);
        }

        return count + alreadyProcessed;
    }

    /** Zahl zugeordneter Mails bzw. erzeugter Dokumente und der Mails, deren Anhänge nicht eingelesen werden konnten. */
    private record Lauf(int zugeordnet, int anhangFehler) {
    }

    /**
     * Ordnet die Mails dem Lieferanten zu (Anfrage-Verdacht weg, sofort gespeichert) und liest ihre Anhänge
     * (Rechnungen, ABs, …) nacheinander ein. Ein Fehler beim Einlesen stoppt die übrigen Mails nicht.
     */
    private Lauf ordneZuUndLiesAnhaenge(Lieferanten lieferant, List<Email> emails) {
        int zugeordnet = 0;
        int fehler = 0;
        for (Email email : emails) {
            email.assignToLieferant(lieferant);
            email.setPotentialInquiry(false);
            email.setInquiryScore(0);
            // saveAndFlush: jede Mail in eigener Mini-Transaktion sofort festschreiben
            emailRepository.saveAndFlush(email);
            log.info("[EmailBackfill] Email {} dem Lieferant {} zugeordnet", email.getId(), lieferant.getId());
            try {
                int processed = emailAttachmentProcessingService.processLieferantAttachments(email);
                log.info("[EmailBackfill] Anhänge für Email {} verarbeitet: {} Dokumente erstellt",
                        email.getId(), processed);
            } catch (Exception e) {
                log.error("[EmailBackfill] Error processing attachments for email {}: {}", email.getId(),
                        e.getMessage());
                fehler++;
            }
            zugeordnet++;
        }
        return new Lauf(zugeordnet, fehler);
    }

    /**
     * Liest bei schon zugeordneten Mails des Lieferanten noch nicht eingelesene PDF-Anhänge ein (ZUGFeRD-XML
     * steckt im PDF). Lädt die Anhänge gleich mit, gegen LazyInitializationException im asynchronen Lauf.
     *
     * @return Zahl erzeugter Dokumente und fehlgeschlagener Mails
     */
    private Lauf liesOffeneAnhaengeEin(Long lieferantId) {
        List<Email> zugeordnete = emailRepository.findByLieferantIdWithAttachments(lieferantId);
        log.info("[EmailBackfill] Prüfe {} bereits zugeordnete Emails auf unverarbeitete Anhänge",
                zugeordnete.size());
        int dokumente = 0;
        int fehler = 0;
        for (Email email : zugeordnete) {
            if (!hatOffenesPdf(email)) {
                continue;
            }
            try {
                int processed = emailAttachmentProcessingService.processLieferantAttachments(email);
                if (processed > 0) {
                    dokumente += processed;
                    log.info("[EmailBackfill] Email {}: {} Dokumente aus Anhängen erstellt", email.getId(), processed);
                }
            } catch (Exception e) {
                log.error("[EmailBackfill] Fehler bei Anhang-Verarbeitung für bereits zugeordnete Email {}: {}",
                        email.getId(), e.getMessage());
                fehler++;
            }
        }
        return new Lauf(dokumente, fehler);
    }

    private static boolean hatOffenesPdf(Email email) {
        return email.getAttachments() != null && email.getAttachments().stream()
                .anyMatch(att -> !Boolean.TRUE.equals(att.getAiProcessed())
                        && att.getOriginalFilename() != null
                        && att.getOriginalFilename().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf"));
    }

    private void entferneAnfrageVerdacht(Lieferanten lieferant, List<Email> anfragen) {
        for (Email email : anfragen) {
            email.setPotentialInquiry(false);
            email.setInquiryScore(0);
            emailRepository.saveAndFlush(email);
            log.info("[EmailBackfill] Inquiry-Flag entfernt für Email {} (Lieferant {})", email.getId(),
                    lieferant.getId());
        }
    }

    private int handleAnfrageBackfill(EmailAddressChangedEvent event) {
        Anfrage anfrage = anfrageRepository.findById(event.getEntityId()).orElse(null);
        if (anfrage == null) {
            return 0;
        }

        int count = 0;
        for (String address : event.getNewAddresses()) {
            List<Email> emails = emailRepository.findUnassignedByAddress(address);
            for (Email email : emails) {
                // Double check if it really matches (query is LIKE)
                // Actually the query filters well enough for now
                email.assignToAnfrage(anfrage);
                emailRepository.save(email);
                count++;
            }
        }
        return count;
    }

    private int handleProjektBackfill(EmailAddressChangedEvent event) {
        Projekt projekt = projektRepository.findById(event.getEntityId()).orElse(null);
        if (projekt == null) {
            return 0;
        }

        int count = 0;
        for (String address : event.getNewAddresses()) {
            List<Email> emails = emailRepository.findUnassignedByAddress(address);
            for (Email email : emails) {
                email.assignToProjekt(projekt);
                emailRepository.save(email);
                count++;
            }
        }
        return count;
    }

    private String extractDomain(String email) {
        if (email == null || !email.contains("@"))
            return null;
        return email.substring(email.lastIndexOf("@") + 1).trim().toLowerCase();
    }
}
