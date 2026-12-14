package org.example.kalkulationsprogramm.service.terminkalender;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.KalenderEintragArt;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.KalenderEintragRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.KalenderService;
import org.example.kalkulationsprogramm.service.KalenderService.KalenderBetrachter;
import org.example.kalkulationsprogramm.service.KalenderService.TerminDaten;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Legt zu einer Website-Anfrage den ganztägigen Termin „Rückmeldung: Kunde – Bauvorhaben“ am letzten Tag der
 * Antwortfrist an ({@link AnfrageAntwortFrist}). Teilnehmer: alle aktiven Mitarbeiter in Abteilungen mit
 * „Webseiten-Anfragen“; gibt es keine, wird es ein Firmentermin (sieht die ganze Firma).
 *
 * <p>Läuft <b>nach</b> dem Commit der Anfrage in einer eigenen Transaktion: Ein Fehler (in PostgreSQL bricht
 * schon ein fehlgeschlagener Befehl die ganze Transaktion ab) darf die Anfrage nie verhindern. Fehler werden nur
 * mit der Anfrage-ID protokolliert, ohne Kundendaten.
 */
@Service
@Slf4j
public class AnfrageAntwortFristService {

    static final int MAX_TITEL = 255;
    private static final DateTimeFormatter DATUM_DE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    /** Angelegt im Namen des Systems: darf Firmentermine anlegen, hat keinen Ersteller. */
    private static final KalenderBetrachter SYSTEM = new KalenderBetrachter(null, true);

    private final AnfrageRepository anfrageRepository;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final KalenderEintragRepository kalenderEintragRepository;
    private final KalenderService kalenderService;
    private final AnfrageAntwortFrist antwortFrist;
    private final TransactionTemplate eigeneTransaktion;

    public AnfrageAntwortFristService(AnfrageRepository anfrageRepository, MitarbeiterRepository mitarbeiterRepository,
            KalenderEintragRepository kalenderEintragRepository, KalenderService kalenderService,
            AnfrageAntwortFrist antwortFrist, PlatformTransactionManager transactionManager) {
        this.anfrageRepository = anfrageRepository;
        this.mitarbeiterRepository = mitarbeiterRepository;
        this.kalenderEintragRepository = kalenderEintragRepository;
        this.kalenderService = kalenderService;
        this.antwortFrist = antwortFrist;
        this.eigeneTransaktion = new TransactionTemplate(transactionManager);
        this.eigeneTransaktion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Für {@code AnfrageFunnelService}: legt den Termin nach dem Commit an (ohne Transaktion sofort). Wirft nie. */
    public void legeFristAnNachCommit(Long anfrageId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    legeFristAnSicher(anfrageId);
                }
            });
        } else {
            legeFristAnSicher(anfrageId);
        }
    }

    private void legeFristAnSicher(Long anfrageId) {
        try {
            eigeneTransaktion.executeWithoutResult(status -> legeFristAn(anfrageId));
        } catch (RuntimeException e) {
            log.error("Rückmelde-Termin für Anfrage {} konnte nicht angelegt werden ({})", anfrageId,
                    e.getClass().getSimpleName());
        }
    }

    /** Legt den Termin an, wenn die Frist eingeschaltet ist und es noch keinen gibt. */
    void legeFristAn(Long anfrageId) {
        AnfrageFristEinstellung frist = antwortFrist.einstellung();
        if (!frist.aktiv() || kalenderEintragRepository.existsByAnfrageIdAndArt(anfrageId, KalenderEintragArt.ANFRAGE_FRIST)) {
            return;
        }
        Anfrage anfrage = anfrageRepository.findById(anfrageId).orElse(null);
        if (anfrage == null) {
            return;
        }
        LocalDate eingang = AnfrageAntwortFrist.eingang(anfrage);
        List<Long> teilnehmer = mitarbeiterRepository.findAktiveIdsMitWebseitenAnfragen();
        Kunde kunde = anfrage.getKunde();
        TerminDaten daten = new TerminDaten(titel(anfrage),
                "Website-Anfrage vom " + eingang.format(DATUM_DE) + ". Spätestens heute zurückmelden.",
                antwortFrist.datumFuer(eingang, frist.bisWerktage()), null, null, true, null,
                null, kunde != null ? kunde.getId() : null, null, anfrage.getId(), teilnehmer);
        kalenderService.erstellen(daten, SYSTEM, KalenderEintragArt.ANFRAGE_FRIST);
        log.info("Rückmelde-Termin für Anfrage {} angelegt ({} Teilnehmer)", anfrageId, teilnehmer.size());
    }

    private static String titel(Anfrage anfrage) {
        String kunde = anfrage.getKunde() != null && anfrage.getKunde().getName() != null
                ? anfrage.getKunde().getName().strip() : "";
        String bauvorhaben = anfrage.getBauvorhaben() != null ? anfrage.getBauvorhaben().strip() : "";
        String name = kunde.isEmpty() ? "Website-Anfrage" : kunde;
        String titel = "Rückmeldung: " + name + (bauvorhaben.isEmpty() ? "" : " – " + bauvorhaben);
        return titel.length() > MAX_TITEL ? titel.substring(0, MAX_TITEL) : titel;
    }
}
