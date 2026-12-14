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
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung.Lauf;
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
 * Adresse → nichts. Die Arbeit macht {@link LieferantMailRueckwirkung} (derselbe Weg wie der einmalige
 * Nachlauf für bestehende Ansprechpartner), hier ohne Budget: Jede zugeordnete Mail liest ihre Anhänge
 * sofort ein, danach folgen offene PDF/XML-Anhänge schon zugeordneter Mails. Vorher lädt der Listener die
 * Mail-Zuordnung selbst neu: Er läuft asynchron nach dem Commit und sieht damit die neue Adresse sicher,
 * egal in welcher Reihenfolge andere Nach-Commit-Aufgaben laufen.</p>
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
    private final org.example.kalkulationsprogramm.service.EmailAutoAssignmentService emailAutoAssignmentService;
    private final LieferantEmailResolver lieferantEmailResolver;
    private final LieferantMailRueckwirkung rueckwirkung;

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

        Lauf lauf = Lauf.LEER;
        for (String address : event.getNewAddresses()) {
            lauf = lauf.plus(rueckwirkung.ordneAdresseZu(lieferant, address, true));
        }
        // Auch schon zugeordnete Mails, deren PDF/XML-Anhänge noch nicht eingelesen sind
        lauf = lauf.plus(rueckwirkung.liesOffeneAnhaengeEin(lieferant.getId()));

        if (lauf.dokumente() > 0) {
            log.info("[EmailBackfill] {} Dokumente aus bereits zugeordneten Emails erstellt", lauf.dokumente());
        }
        if (lauf.anhangFehler() > 0) {
            log.warn("[EmailBackfill] Lieferant {}: {} E-Mails hatten Fehler bei Anhang-Verarbeitung",
                    event.getEntityId(), lauf.anhangFehler());
        }
        return lauf.zugeordnet() + lauf.dokumente();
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
}
