package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.BenachrichtigungErledigt;
import org.example.kalkulationsprogramm.repository.BenachrichtigungErledigtRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Merkt sich pro Benutzer, welche Einträge der Glocke erledigt sind.
 *
 * <p>Ereignisse (neuer Lieferschein, Termin, Bautagebuch …) bleiben nach dem Wegklicken weg.
 * Dauer-Hinweise – Dinge, die offen bleiben, bis jemand sie bearbeitet (überfällige Rechnung,
 * offener Urlaubsantrag …) – erinnern nach {@link #ERINNERN_NACH_TAGEN} Tagen erneut.
 *
 * <p>Webseiten-Anfragen verschwinden von selbst, sobald wir dem Kunden geantwortet haben.
 * Wer eine trotzdem wegklickt (z. B. nach einem Anruf), hat sie erledigt – für immer.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BenachrichtigungErledigtService {

    /** Nach so vielen Tagen meldet sich ein weggeklickter Dauer-Hinweis wieder. */
    static final int ERINNERN_NACH_TAGEN = 7;

    /** Länger als jedes Zeitfenster der Glocke (max. 30 Tage) – danach kann ein Eintrag nicht mehr auftauchen. */
    static final int AUFBEWAHREN_TAGE = 45;

    /**
     * Webseiten-Anfragen haben kein Zeitfenster: Eine offene Anfrage taucht auch nach Monaten
     * noch auf. Ihr „Erledigt“ darf deshalb beim Aufräumen nicht gelöscht werden.
     */
    static final String WEBSEITEN_ANFRAGEN_MUSTER = "ANFRAGE_WEBSEITE:%";

    /**
     * Auch der Vorschlag, zum genehmigten Urlaub eine Abwesenheit einzustellen, hat kein Zeitfenster: Er bliebe bis zum
     * Ende des Urlaubs, und der kann Monate voraus liegen. Weggeklickt heißt: für diesen Urlaub nicht mehr fragen.
     */
    static final String ABWESENHEIT_VORSCHLAG_MUSTER = MeinUrlaubBenachrichtigungen.VORSCHLAG + ":%";

    /** Auch „Organigramm prüfen“ bleibt ohne Zeitfenster stehen, bis das Organigramm wieder gespeichert wird. */
    static final String ORGANIGRAMM_MUSTER = OrganigrammBenachrichtigungen.TYP + ":%";

    /** Auch ein nicht gelesenes Zeugnis bleibt ohne Zeitfenster stehen; ein neuer Fehlschlag hat einen neuen Schlüssel. */
    static final String ZEUGNIS_MUSTER = ZeugnisBenachrichtigungen.EINTRAG + ":%";

    /** Ebenso eine neu aufzuteilende Rechnung, bis jemand die Aufteilung speichert. */
    static final String AUFTEILUNG_MUSTER = RechnungsAufteilungBenachrichtigungen.EINTRAG + ":%";

    /**
     * Arten, die offen bleiben, bis jemand sie bearbeitet – sie erinnern nach einer Woche erneut.
     * SICHERUNG/UPDATE: Eine weggeklickte Meldung „seit über einem Tag keine Sicherung“ darf nicht
     * für immer verschwinden, solange die Sicherung weiter ausfällt.
     */
    static final Set<String> DAUER_HINWEISE = Set.of(
            UrlaubsantraegeBenachrichtigungen.OFFEN, UrlaubsantraegeBenachrichtigungen.RUECKZUG,
            LangeKrankheitBenachrichtigungen.VIER_WOCHEN, LangeKrankheitBenachrichtigungen.UMSTELLEN,
            LangeKrankheitBenachrichtigungen.URLAUB, LangeKrankheitBenachrichtigungen.GESPRAECH, "EINGANG_FAELLIG", "AUSGANG_UEBERFAELLIG",
            "REKLAMATION", "MONATSABSCHLUSS", "SPRACHNACHRICHT", "VERPASSTER_ANRUF", "SICHERUNG", "UPDATE");

    private final BenachrichtigungErledigtRepository repository;
    private final FrontendUserProfileRepository benutzerRepository;
    private final PlatformTransactionManager transactionManager;

    /** Schlüssel, die für den Benutzer gerade als erledigt gelten. Ohne Benutzer: keine. */
    @Transactional(readOnly = true)
    public Set<String> erledigteSchluessel(Long benutzerId) {
        if (benutzerId == null) {
            return Set.of();
        }
        LocalDateTime erinnernAb = LocalDateTime.now().minusDays(ERINNERN_NACH_TAGEN);
        return repository.findByBenutzerId(benutzerId).stream()
                .filter(e -> !istDauerHinweis(e.getSchluessel()) || e.getErledigtAm().isAfter(erinnernAb))
                .map(BenachrichtigungErledigt::getSchluessel)
                .collect(Collectors.toSet());
    }

    /**
     * Merkt die Schlüssel als erledigt. Schon gemerkte bekommen den aktuellen Zeitpunkt –
     * so zählt die Woche für einen erneut weggeklickten Dauer-Hinweis von vorn.
     *
     * <p>Klickt der Benutzer doppelt oder in zwei Tabs, legt die andere Anfrage denselben Eintrag
     * womöglich gerade an (Eindeutigkeit je Benutzer und Schlüssel). Dann ein zweiter Versuch in
     * einer frischen Transaktion – der findet die Zeilen schon vor und aktualisiert sie nur.
     */
    public void merken(Long benutzerId, Collection<String> schluessel) {
        if (benutzerId == null || schluessel == null || schluessel.isEmpty()) {
            return;
        }
        Set<String> eindeutig = new LinkedHashSet<>(schluessel);
        TransactionTemplate transaktion = new TransactionTemplate(transactionManager);
        transaktion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            transaktion.executeWithoutResult(status -> speichern(benutzerId, eindeutig));
        } catch (DataIntegrityViolationException gleichzeitigAngelegt) {
            transaktion.executeWithoutResult(status -> speichern(benutzerId, eindeutig));
        }
    }

    private void speichern(Long benutzerId, Set<String> schluessel) {
        LocalDateTime jetzt = LocalDateTime.now();
        Map<String, BenachrichtigungErledigt> vorhanden = repository
                .findByBenutzerIdAndSchluesselIn(benutzerId, schluessel).stream()
                .collect(Collectors.toMap(BenachrichtigungErledigt::getSchluessel, Function.identity(), (a, b) -> a));
        var benutzer = benutzerRepository.getReferenceById(benutzerId);
        var speichern = schluessel.stream().map(s -> {
            BenachrichtigungErledigt eintrag = vorhanden.get(s);
            if (eintrag == null) {
                eintrag = new BenachrichtigungErledigt();
                eintrag.setBenutzer(benutzer);
                eintrag.setSchluessel(s);
            }
            eintrag.setErledigtAm(jetzt);
            return eintrag;
        }).toList();
        // Sofort schreiben, damit ein Konflikt hier auffällt und nicht erst beim Abschluss.
        repository.saveAllAndFlush(speichern);
    }

    /** Täglich: Einträge, die nicht mehr in der Glocke auftauchen können, löschen. */
    @Scheduled(cron = "0 20 3 * * *")
    @Transactional
    public void aufraeumen() {
        int geloescht = repository.deleteAelterAls(
                LocalDateTime.now().minusDays(AUFBEWAHREN_TAGE), WEBSEITEN_ANFRAGEN_MUSTER, ABWESENHEIT_VORSCHLAG_MUSTER,
                ORGANIGRAMM_MUSTER, ZEUGNIS_MUSTER, AUFTEILUNG_MUSTER);
        if (geloescht > 0) {
            log.info("Glocke: {} alte erledigte Einträge gelöscht", geloescht);
        }
    }

    static boolean istDauerHinweis(String schluessel) {
        int trenner = schluessel == null ? -1 : schluessel.indexOf(':');
        return trenner > 0 && DAUER_HINWEISE.contains(schluessel.substring(0, trenner));
    }
}
