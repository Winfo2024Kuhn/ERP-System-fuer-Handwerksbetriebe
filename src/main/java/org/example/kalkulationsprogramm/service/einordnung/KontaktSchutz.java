package org.example.kalkulationsprogramm.service.einordnung;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent;
import org.example.kalkulationsprogramm.event.EmailAddressChangedEvent.EntityType;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Neuer Kontakt repariert Fehlalarme: Wird eine Adresse als Kunde, Lieferant, Steuerberater oder
 * Ansprechpartner eines Lieferanten eingetragen, holt {@link EinordnungService#schuetzeAlsBekanntenKontakt}
 * den automatischen Spam dieser Adresse geschützt in den Posteingang.
 *
 * <p><b>Warum ein Ereignis statt eines direkten Aufrufs:</b> Die Stellen, die Adressen eintragen,
 * melden das schon heute über {@link EmailAddressChangedEvent} (für den Backfill). Ein zweiter
 * Zuhörer hält Kunden-, Lieferanten- und Steuerberater-Code frei von der Einordnung, und neue
 * Kontaktarten brauchen nur das Ereignis. Das öffentliche Anfrageformular der Website meldet
 * bewusst nichts: Sonst könnte ein Fremder beliebige Adressen aus dem Spam holen.</p>
 *
 * <p><b>Ablauf:</b> erst nach dem Commit des Kontakts (auch wenn ohne Transaktion gemeldet),
 * synchron und vor dem asynchronen Backfill. Seitenweise nach ID, jede Seite in einer eigenen
 * Transaktion mit Zeilensperre. Ist eine Mail länger gesperrt, wird die Seite Mail für Mail
 * wiederholt und nur die gesperrte übersprungen. Fehler werden nur protokolliert (ohne Adresse):
 * Das Speichern des Kontakts scheitert nie daran.</p>
 */
@Component
@Slf4j
public class KontaktSchutz {

    /** Kontaktarten, deren Adressen Spam-Fehlalarme reparieren. */
    static final Set<EntityType> KONTAKTE = EnumSet.of(EntityType.KUNDE, EntityType.LIEFERANT,
            EntityType.STEUERBERATER, EntityType.ANSPRECHPARTNER);

    /** So viele Mails je Seite und Transaktion. */
    static final int SEITE = 100;

    private final EinordnungService kern;
    private final EmailRepository emails;
    private final TransactionOperations transaktion;

    @Autowired
    public KontaktSchutz(EinordnungService kern, EmailRepository emails,
            PlatformTransactionManager transactionManager) {
        this(kern, emails, neueTransaktion(transactionManager));
    }

    KontaktSchutz(EinordnungService kern, EmailRepository emails, TransactionOperations transaktion) {
        this.kern = kern;
        this.emails = emails;
        this.transaktion = transaktion;
    }

    @Order(Ordered.HIGHEST_PRECEDENCE)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void kontaktAdressenGeaendert(EmailAddressChangedEvent ereignis) {
        if (!KONTAKTE.contains(ereignis.getEntityType())) {
            return;
        }
        int geschuetzt = 0;
        for (String adresse : EmailAddressChangedEvent.normalisiert(ereignis.getNewAddresses())) {
            try {
                geschuetzt += schuetzeAdresse(adresse);
            } catch (RuntimeException e) {
                // Ohne Adresse im Log (DSGVO).
                log.warn("[Einordnung] Spam-Schutz für {} {} fehlgeschlagen: {}", ereignis.getEntityType(),
                        ereignis.getEntityId(), e.getClass().getSimpleName());
            }
        }
        if (geschuetzt > 0) {
            log.info("[Einordnung] {} Spam-Mails von {} {} in den Posteingang geholt (bekannter Kontakt)",
                    geschuetzt, ereignis.getEntityType(), ereignis.getEntityId());
        }
    }

    /** Alle Seiten automatischen Spams einer (normalisierten) Adresse. @return Zahl geschützter Mails */
    int schuetzeAdresse(String adresse) {
        Pageable seite = PageRequest.of(0, SEITE);
        int geschuetzt = 0;
        List<Long> ids = kandidaten(adresse, 0L, seite);
        while (!ids.isEmpty()) {
            geschuetzt += schuetzeSeite(ids);
            ids = kandidaten(adresse, ids.get(ids.size() - 1), seite);
        }
        return geschuetzt;
    }

    private List<Long> kandidaten(String adresse, long nachId, Pageable seite) {
        List<Long> ids = transaktion.execute(status -> emails.findIdsAutomatischerSpamVon(adresse, nachId, seite));
        return ids == null ? List.of() : ids;
    }

    private int schuetzeSeite(List<Long> ids) {
        try {
            return inEigenerTransaktion(ids);
        } catch (PessimisticLockingFailureException e) {
            int geschuetzt = 0;
            for (Long id : ids) {
                try {
                    geschuetzt += inEigenerTransaktion(List.of(id));
                } catch (PessimisticLockingFailureException gesperrt) {
                    log.warn("[Einordnung] Mail {} ist gerade gesperrt, Spam-Schutz übersprungen", id);
                }
            }
            return geschuetzt;
        }
    }

    private int inEigenerTransaktion(List<Long> ids) {
        Integer anzahl = transaktion.execute(status -> kern.schuetzeAlsBekanntenKontakt(ids));
        return anzahl == null ? 0 : anzahl;
    }

    private static TransactionOperations neueTransaktion(PlatformTransactionManager transactionManager) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }
}
