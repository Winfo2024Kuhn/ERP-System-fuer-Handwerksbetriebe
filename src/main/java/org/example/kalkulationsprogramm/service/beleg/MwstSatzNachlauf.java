package org.example.kalkulationsprogramm.service.beleg;

import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository.PositionsSatz;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.util.MwstSatz;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Bringt gespeicherte MwSt-Sätze in die richtige Einheit (Issue #577): Belege und Positionen in Prozent,
 * Lieferantenrechnungen als Anteil. Bis zur Korrektur schrieb der Belegscanner 0,19 statt 19 an den Beleg.
 *
 * <p>Keine Migration, weil jede Änderung an einem Beleg ins Prüfprotokoll gehört. Je Beleg eine Transaktion mit genau
 * einem Eintrag; festgeschriebene Belege bleiben unverändert (die Ausgaben rechnen deren Satz um). Es ändert sich nur
 * der Satz, nie ein Betrag. Umgerechnet wird nur, was eindeutig ist (0,07 und 0,19); schon gerundete Sätze wie 0,11
 * werden bei jedem Start nur gemeldet. Idempotent: Gefunden wird nur, was noch falsch ist – darum ohne Merker bei jedem Start.
 */
@Slf4j
@Service
public class MwstSatzNachlauf {

    private final BelegRepository belege;
    private final BelegPositionRepository positionen;
    private final LieferantGeschaeftsdokumentRepository rechnungen;
    private final BelegAuditService auditService;
    private final TransactionTemplate transaktion;

    public MwstSatzNachlauf(BelegRepository belege, BelegPositionRepository positionen,
                            LieferantGeschaeftsdokumentRepository rechnungen, BelegAuditService auditService,
                            PlatformTransactionManager transactionManager) {
        this.belege = belege;
        this.positionen = positionen;
        this.rechnungen = rechnungen;
        this.auditService = auditService;
        this.transaktion = new TransactionTemplate(transactionManager);
    }

    public void laufe() {
        int korrigiert = 0;
        for (Long id : belege.findIdsOffenerMitMwstSatz(MwstSatz.EINDEUTIGE_ANTEILE)) {
            try {
                if (Boolean.TRUE.equals(transaktion.execute(status -> korrigiere(id)))) {
                    log.warn("[MwSt-Nachlauf] Beleg {}: Firmenanteil (netto) wurde mit falschem Satz gerechnet, "
                            + "bitte prüfen", id);
                }
                korrigiert++;
            } catch (RuntimeException e) {
                // Nur ID und Fehlerart: Ein Beleg hält die anderen nicht auf, der nächste Start versucht es erneut.
                log.warn("[MwSt-Nachlauf] Beleg {} übersprungen: {}", id, e.getClass().getSimpleName());
            }
        }
        List<Long> unklar = belege.findIdsOffenerMitUnklaremMwstSatz(MwstSatz.EINDEUTIGE_ANTEILE);
        if (!unklar.isEmpty()) {
            log.warn("[MwSt-Nachlauf] MwSt-Satz unklar, bitte prüfen – Belege {}", unklar);
        }
        Integer anRechnungen = transaktion.execute(status -> korrigiereRechnungen());
        long festgeschrieben = belege.countFestgeschriebeneMitMwstSatzAlsAnteil();
        if (korrigiert > 0 || anRechnungen > 0 || festgeschrieben > 0) {
            log.info("[MwSt-Nachlauf] {} Belege und {} Lieferantenrechnungen korrigiert, {} festgeschriebene Belege "
                    + "bleiben unverändert", korrigiert, anRechnungen, festgeschrieben);
        }
    }

    /** @return {@code true}, wenn eine umgerechnete Position in den gespeicherten Firmenbeträgen steckt */
    private boolean korrigiere(Long id) {
        // Erst die Kette sperren, dann laden: So kann kein Monatsabschluss dazwischen festschreiben.
        auditService.sperreKette();
        Beleg beleg = belege.findById(id).orElse(null);
        if (beleg == null || beleg.istFestgeschrieben()) {
            return false;
        }
        List<String> geaendert = new ArrayList<>();
        BigDecimal alt = beleg.getMwstSatz();
        if (MwstSatz.istEindeutigerAnteil(alt)) {
            beleg.setMwstSatz(MwstSatz.alsProzent(alt));
            geaendert.add("MwSt-Satz " + text(alt) + " -> " + text(beleg.getMwstSatz()));
        }
        List<PositionsSatz> umgerechnet = positionen.findSaetze(id, MwstSatz.EINDEUTIGE_ANTEILE).stream()
                .filter(p -> positionen.ersetzeMwstSatz(
                        p.getId(), p.getMwstSatz(), MwstSatz.alsProzent(p.getMwstSatz())) > 0)
                .toList();
        if (!umgerechnet.isEmpty()) {
            geaendert.add("MwSt-Satz bei " + umgerechnet.size() + " Position(en) in Prozent umgerechnet");
        }
        boolean firmenanteilPruefen = beleg.istTeilweiseFirma()
                && umgerechnet.stream().anyMatch(PositionsSatz::getIstFuerFirma);
        if (firmenanteilPruefen) {
            geaendert.add("Firmenanteil netto bitte prüfen");
        }
        if (geaendert.isEmpty()) {
            return false;
        }
        auditService.protokolliereAenderung(beleg, null,
                "Automatische Korrektur: " + String.join(", ", geaendert) + " (Issue #577)", null);
        return firmenanteilPruefen;
    }

    /** Auch genehmigte Rechnungen: Nur die Einheit ändert sich. Je Satz ein UPDATE, das keine anderen Felder anfasst. */
    private int korrigiereRechnungen() {
        int anzahl = 0;
        for (BigDecimal prozent : rechnungen.findMwstSaetzeInProzent()) {
            anzahl += rechnungen.ersetzeMwstSatz(prozent, MwstSatz.alsAnteil(prozent));
        }
        return anzahl;
    }

    private static String text(BigDecimal satz) {
        return satz.stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
