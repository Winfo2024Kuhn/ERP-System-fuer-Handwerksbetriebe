package org.example.kalkulationsprogramm.service.dokumentbetrag;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentAuditService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.service.steuer.SteuerRechnung;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Trägt bei Angeboten, Nachtragsangeboten und Auftragsbestätigungen ohne gespeicherten Bruttobetrag
 * die Beträge aus ihren eigenen Positionen nach ({@link DokumentBetrag}) und rechnet danach den
 * Auftragspreis der betroffenen Projekte bzw. den Betrag der Anfragen neu.
 *
 * <p>Anlass: Auftragsbestätigungen aus der digitalen Annahme wurden vor #365 ohne Betrag angelegt.
 * Sie ersetzten ihr Angebot im Auftragspreis und zählten als 0 – nach einer Abschlagsrechnung stand
 * der Abschlag als Auftragspreis am Projekt.</p>
 *
 * <p>Läuft einmal kurz nach jedem Start im Hintergrund (kein Handgriff auf dem Server nötig), in
 * Blöcken mit einer Transaktion je Dokument (Betrag und Preisneuberechnung gemeinsam). Idempotent: Er fasst nur Dokumente mit
 * {@code betrag_brutto IS NULL} an; ein zweiter Lauf findet nichts mehr. Geschrieben werden nur
 * {@code betrag_netto} (wenn leer) und {@code betrag_brutto} – Positionen, Texte und MwSt-Satz
 * bleiben unverändert, auch bei digital angenommenen Dokumenten. Ist das Dokument gesperrt
 * (digital angenommen, storniert oder gebucht), steht die Ergänzung als „geändert“ im GoBD-Verlauf.
 * Dokumente ohne lesbare Positionen bleiben ohne Betrag (nur ihre ID ins Log). Kein Kontakt nach
 * außen; ins Log kommen nur IDs und Zahlen.</p>
 */
@Slf4j
@Service
public class FehlendeDokumentbetraegeNachtrag {

    static final int BLOCK = 100;

    /** Typen, deren Betrag sich aus den eigenen Positionen ergibt (siehe {@link DokumentBetrag}). */
    static final Set<AusgangsGeschaeftsDokumentTyp> TYPEN = EnumSet.of(
            AusgangsGeschaeftsDokumentTyp.ANGEBOT,
            AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT,
            AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);

    /** Schutz gegen eine Endlosschleife, falls die Auswahl nicht weiterkommt. */
    private static final int MAX_BLOECKE = 10_000;

    private final AusgangsGeschaeftsDokumentRepository repository;
    private final AusgangsGeschaeftsDokumentAuditService auditService;
    private final ProjektpreisService projektpreisService;
    private final TransactionTemplate transaktion;
    private final boolean aktiv;

    public FehlendeDokumentbetraegeNachtrag(AusgangsGeschaeftsDokumentRepository repository,
            AusgangsGeschaeftsDokumentAuditService auditService, ProjektpreisService projektpreisService,
            PlatformTransactionManager transaktionen,
            @Value("${dokument.betragsnachtrag.aktiv:true}") boolean aktiv) {
        this.repository = repository;
        this.auditService = auditService;
        this.projektpreisService = projektpreisService;
        this.transaktion = new TransactionTemplate(transaktionen);
        this.aktiv = aktiv;
    }

    /** Einmal je Start; Fehler werden geloggt, der nächste Start versucht es erneut. */
    @Scheduled(initialDelayString = "${dokument.betragsnachtrag.start-ms:120000}", fixedDelay = Long.MAX_VALUE)
    public void geplant() {
        if (!aktiv) {
            return;
        }
        try {
            nachtragen();
        } catch (RuntimeException e) {
            log.warn("[Betragsnachtrag] abgebrochen, nächster Versuch beim nächsten Start: {}",
                    e.getClass().getSimpleName());
        }
    }

    /**
     * Ergänzt alle fehlenden Beträge und rechnet die betroffenen Preise neu.
     *
     * <p>Betrag und Preisneuberechnung laufen je Dokument in <b>einer</b> Transaktion: Scheitert die
     * Neuberechnung von Projekt oder Anfrage, rollt auch der Betrag zurück. Das Dokument bleibt dann
     * ohne Betrag und wird beim nächsten Start erneut gefunden – so kann kein Projekt mit ergänztem
     * Betrag, aber altem Preis liegen bleiben. Ein Fehler betrifft nur sein eigenes Dokument; der Lauf
     * geht mit dem nächsten weiter. Hat ein Projekt mehrere Dokumente ohne Betrag, wird sein Preis je
     * Dokument neu gerechnet; schon der erste Lauf ist richtig, weil der Preis fehlende Beträge aus den
     * Positionen nimmt ({@link DokumentBetrag#brutto}).</p>
     */
    public Ergebnis nachtragen() {
        Set<Long> projekte = new LinkedHashSet<>();
        int ergaenzt = 0;
        int ohneBetrag = 0;
        int fehlgeschlagen = 0;
        long nachId = 0L;
        for (int block = 0; block < MAX_BLOECKE; block++) {
            List<Long> ids = repository.findIdsOhneBruttoBetrag(TYPEN, nachId, PageRequest.of(0, BLOCK));
            for (Long id : ids) {
                Schritt schritt;
                try {
                    schritt = transaktion.execute(status -> ergaenzeUndRechneNeu(id));
                } catch (RuntimeException e) {
                    fehlgeschlagen++;
                    log.warn("[Betragsnachtrag] Dokument {} übersprungen ({}), nächster Versuch beim nächsten "
                            + "Start", id, e.getClass().getSimpleName());
                    continue;
                }
                if (schritt == null || schritt.art() == Art.UNVERAENDERT) {
                    continue;
                }
                if (schritt.art() == Art.OHNE_BETRAG) {
                    ohneBetrag++;
                    continue;
                }
                ergaenzt++;
                if (schritt.projektId() != null) {
                    projekte.add(schritt.projektId());
                }
            }
            if (ids.size() < BLOCK) {
                break;
            }
            nachId = ids.get(ids.size() - 1);
        }
        if (ergaenzt > 0 || ohneBetrag > 0 || fehlgeschlagen > 0) {
            log.info("[Betragsnachtrag] {} Dokumente mit Betrag ergänzt, {} ohne lesbare Positionen, {} "
                    + "übersprungen, {} Projektpreise neu berechnet", ergaenzt, ohneBetrag, fehlgeschlagen,
                    projekte.size());
        }
        return new Ergebnis(ergaenzt, ohneBetrag, fehlgeschlagen, projekte.size());
    }

    /** Läuft in der Transaktion des Dokuments; wirft die Preisberechnung, rollt alles zurück. */
    private Schritt ergaenzeUndRechneNeu(Long id) {
        Schritt schritt = ergaenze(id);
        if (schritt.art() == Art.ERGAENZT) {
            if (schritt.projektId() != null) {
                projektpreisService.aktualisiereProjektPreisAusDokumenten(schritt.projektId());
            }
            if (schritt.anfrageId() != null) {
                projektpreisService.aktualisiereAnfragePreisAusDokumenten(schritt.anfrageId());
            }
        }
        return schritt;
    }

    private Schritt ergaenze(Long id) {
        AusgangsGeschaeftsDokument dokument = repository.findById(id).orElse(null);
        if (dokument == null || dokument.getBetragBrutto() != null || dokument.isStorniert()) {
            return Schritt.UNVERAENDERT;
        }
        BigDecimal netto = DokumentBetrag.netto(dokument);
        if (netto == null) {
            log.warn("[Betragsnachtrag] Dokument {} hat weder Betrag noch lesbare Positionen", id);
            return Schritt.OHNE_BETRAG;
        }
        BigDecimal brutto = SteuerRechnung.brutto(netto, DokumentBetrag.mwstSatz(dokument));
        boolean gesperrt = !dokument.istBearbeitbar();
        dokument.setBetragNetto(netto);
        dokument.setBetragBrutto(brutto);
        AusgangsGeschaeftsDokument gespeichert = repository.save(dokument);
        if (gesperrt) {
            auditService.protokolliereAenderung(gespeichert, null,
                    "Automatischer Nachtrag: Betrag aus den eigenen Positionen ergänzt (war bei der Erstellung "
                            + "nicht gespeichert), netto " + netto.toPlainString() + ", brutto "
                            + brutto.toPlainString() + ". Positionen unverändert.",
                    null);
        }
        Long projektId = gespeichert.getProjekt() != null ? gespeichert.getProjekt().getId() : null;
        Long anfrageId = gespeichert.getAnfrage() != null ? gespeichert.getAnfrage().getId() : null;
        return new Schritt(Art.ERGAENZT, projektId, anfrageId);
    }

    private enum Art { UNVERAENDERT, OHNE_BETRAG, ERGAENZT }

    /** Ergebnis je Dokument; Projekt und Anfrage nur bei {@link Art#ERGAENZT}. */
    private record Schritt(Art art, Long projektId, Long anfrageId) {
        static final Schritt UNVERAENDERT = new Schritt(Art.UNVERAENDERT, null, null);
        static final Schritt OHNE_BETRAG = new Schritt(Art.OHNE_BETRAG, null, null);
    }

    /**
     * @param ergaenzt         Dokumente, die jetzt einen Betrag haben
     * @param ohneBetrag       Dokumente ohne Betrag und ohne lesbare Positionen (bleiben, wie sie sind)
     * @param fehlgeschlagen   Dokumente, bei denen Betrag oder Preis scheiterte (zurückgerollt, nächster Start)
     * @param projektePreisNeu Projekte, deren Auftragspreis neu berechnet wurde
     */
    public record Ergebnis(int ergaenzt, int ohneBetrag, int fehlgeschlagen, int projektePreisNeu) {
    }
}
