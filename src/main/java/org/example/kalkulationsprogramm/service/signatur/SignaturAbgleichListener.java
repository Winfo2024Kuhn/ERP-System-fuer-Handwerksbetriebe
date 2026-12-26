package org.example.kalkulationsprogramm.service.signatur;

import java.util.List;

import org.example.kalkulationsprogramm.event.SignaturAngabenGeaendert;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Erneuert Signaturen, sobald sich ein Benutzer, sein Mitarbeiter, dessen Abteilung oder sein Postfach geändert hat.
 * Läuft nach dem Commit in eigener Transaktion: Scheitert der Abgleich, ist die Änderung trotzdem gespeichert; der
 * nächste Programmstart holt ihn nach ({@code SignaturAbgleichRunner}).
 */
@Component
@Slf4j
public class SignaturAbgleichListener {

    private final SignaturAbgleich abgleich;
    private final FrontendUserProfileRepository profilRepository;
    private final TransactionOperations eigeneTransaktion;

    @Autowired
    public SignaturAbgleichListener(SignaturAbgleich abgleich, FrontendUserProfileRepository profilRepository,
            PlatformTransactionManager transactionManager) {
        this(abgleich, profilRepository, eigene(transactionManager));
    }

    SignaturAbgleichListener(SignaturAbgleich abgleich, FrontendUserProfileRepository profilRepository,
            TransactionOperations eigeneTransaktion) {
        this.abgleich = abgleich;
        this.profilRepository = profilRepository;
        this.eigeneTransaktion = eigeneTransaktion;
    }

    private static TransactionTemplate eigene(PlatformTransactionManager transactionManager) {
        TransactionTemplate vorlage = new TransactionTemplate(transactionManager);
        vorlage.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return vorlage;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void geaendert(SignaturAngabenGeaendert ereignis) {
        try {
            eigeneTransaktion.executeWithoutResult(status -> abgleich.benutzer(betroffene(ereignis)));
        } catch (RuntimeException e) {
            log.warn("Signaturen zu {} {} konnten nicht erneuert werden ({})", ereignis.quelle(), ereignis.id(),
                    e.getClass().getSimpleName());
        }
    }

    private List<Long> betroffene(SignaturAngabenGeaendert ereignis) {
        return switch (ereignis.quelle()) {
            case BENUTZER -> List.of(ereignis.id());
            case MITARBEITER -> profilRepository.findIdsByMitarbeiter(ereignis.id());
            case ABTEILUNG -> profilRepository.findIdsByAbteilung(ereignis.id());
            case POSTFACH -> profilRepository.findIdsByPostfach(ereignis.id());
        };
    }
}
