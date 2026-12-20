package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.service.PreisUebernahmeEvent;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.hibernate.Hibernate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Meldet die Preisuebernahme fuer einen Beleg an, den der Mail-Weg
 * ({@code EmailAttachmentProcessingService}) gerade gespeichert hat.
 *
 * <p><b>Warum es das braucht.</b> Der Mail-Weg analysiert erst im Speicher
 * ({@code DokumentAnalyseService.analyzeAndReturnData}) und legt den Beleg erst danach an. Die
 * Preisuebernahme der Analyse haengt aber an einem gespeicherten Dokument samt Lieferant - fuer
 * Mail-Belege passierte deshalb nie etwas (seit dem 16.08.2026 kein einziger automatischer
 * Preisstand). Hier laeuft sie nach dem Speichern mit denselben Regeln wie beim Hochladen:
 * {@link PreisQuellen} fuer den Typ, {@link PreisUebernahmeService} ueber das
 * {@link PreisUebernahmeEvent} nach dem Commit (der Aufrufer muss eine Transaktion haben).
 *
 * <p><b>Welcher Typ zaehlt.</b> Bei ZUGFeRD/XML nur der Typ, den die Datei ausdruecklich ausweist
 * ({@link LieferantGeschaeftsdokument#getPreisTyp()}), nie der fuer die Anzeige geratene; bei der
 * KI-Analyse der von der KI erkannte Typ. Wird derselbe Beleg spaeter neu analysiert, entsteht kein
 * zweiter Stand: der Service bremst gleiche Preise und aeltere Belege.
 */
@Component
@RequiredArgsConstructor
public class PreisUebernahmeNachBelegSpeichern {

    private final ApplicationEventPublisher eventPublisher;

    /**
     * @param dokument gespeicherter Beleg mit Lieferant
     * @param analyse  Ergebnis der In-Memory-Analyse mit den ausgelesenen Positionen
     */
    public void meldeAn(LieferantDokument dokument, LieferantGeschaeftsdokument analyse) {
        if (dokument == null || dokument.getLieferant() == null || analyse == null) {
            return;
        }
        PreisQuelle quelle = PreisQuellen.fuer(preisTyp(analyse));
        List<PreisUebernahmeService.Position> positionen = PreisPositionen.ausAnalyse(analyse.getAusgelesenePositionen());
        if (quelle == null || positionen.isEmpty()) {
            return;
        }
        // Der Empfaenger arbeitet nach dem Commit in einer neuen Transaktion; ein Lazy-Proxy
        // waere dort abgehaengt.
        Hibernate.initialize(dokument.getLieferant());
        eventPublisher.publishEvent(new PreisUebernahmeEvent(dokument.getLieferant(), quelle,
                alsDatum(analyse.getDokumentDatum()), analyse.getDokumentNummer(), positionen));
    }

    private static LieferantDokumentTyp preisTyp(LieferantGeschaeftsdokument analyse) {
        String quelle = analyse.getDatenquelle();
        boolean strukturiert = "ZUGFERD".equals(quelle) || "XML".equals(quelle);
        return strukturiert ? analyse.getPreisTyp() : analyse.getDetectedTyp();
    }

    static Date alsDatum(LocalDate datum) {
        return datum == null ? null : Date.from(datum.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
