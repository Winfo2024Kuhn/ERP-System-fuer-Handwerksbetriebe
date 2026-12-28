package org.example.kalkulationsprogramm.service.lieferantbankverbindung;

import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.util.NachCommit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Meldet den {@link BankverbindungAbgleich} für einen Beleg an, der gerade gespeichert wird (E-Mail-Anhang,
 * Hochladen von Hand, gescannter Beleg). Er läuft erst nach dem Commit in eigener Transaktion: Scheitert er, steht
 * der Beleg trotzdem vollständig da, nur ohne Bankverbindung.
 *
 * <p>Ins Log kommen nur Fehlerart und Dokument-ID, nie IBAN oder Name (die Fehlermeldung kann beides enthalten).
 */
@Slf4j
@Component
public class BankverbindungNachBelegSpeichern {

    private final BankverbindungAbgleich abgleich;
    private final LieferantDokumentRepository dokumente;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    private final TransactionTemplate neueTransaktion;

    public BankverbindungNachBelegSpeichern(BankverbindungAbgleich abgleich, LieferantDokumentRepository dokumente,
            LieferantGeschaeftsdokumentRepository geschaeftsdaten, PlatformTransactionManager transactionManager) {
        this.abgleich = abgleich;
        this.dokumente = dokumente;
        this.geschaeftsdaten = geschaeftsdaten;
        this.neueTransaktion = new TransactionTemplate(transactionManager);
        this.neueTransaktion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * @param dokument gespeicherter Beleg (mit ID)
     * @param gelesen  Konto von der Rechnung; {@code null} = nichts zu tun
     */
    public void meldeAn(LieferantDokument dokument, GelesenesBankkonto gelesen) {
        if (gelesen == null) {
            return;
        }
        Long dokumentId = dokument.getId();
        NachCommit.ausfuehren(() -> versuche(dokumentId, gelesen));
    }

    private void versuche(Long dokumentId, GelesenesBankkonto gelesen) {
        try {
            neueTransaktion.executeWithoutResult(status -> dokumente.findById(dokumentId)
                    .ifPresent(dokument -> gleicheAb(dokument, gelesen)));
        } catch (RuntimeException e) {
            log.warn("Bankabgleich für Dokument {} fehlgeschlagen: {}", dokumentId, e.getClass().getSimpleName());
        }
    }

    /**
     * Geschrieben wird nur der Verweis und nur, wenn noch keiner da ist: Was inzwischen jemand an der Rechnung
     * geändert hat, bleibt stehen.
     */
    private void gleicheAb(LieferantDokument dokument, GelesenesBankkonto gelesen) {
        LieferantGeschaeftsdokument ergebnis = new LieferantGeschaeftsdokument();
        abgleich.gleicheAb(ergebnis, dokument, gelesen);
        if (ergebnis.getBankverbindung() != null) {
            geschaeftsdaten.setzeBankverbindungWennLeer(dokument.getId(), ergebnis.getBankverbindung());
        }
    }
}
