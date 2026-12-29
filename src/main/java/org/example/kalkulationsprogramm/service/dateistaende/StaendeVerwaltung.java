package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.DateiStaende;
import org.example.kalkulationsprogramm.domain.DateiStaendeFehler;
import org.example.kalkulationsprogramm.domain.DateiStand;
import org.example.kalkulationsprogramm.domain.DateiStandAnlass;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.DateiStaendeRepository;
import org.example.kalkulationsprogramm.repository.DateiStandRepository;
import org.example.kalkulationsprogramm.util.NachCommit;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Schaltet „Frühere Stände aufheben“ je Datei ein und aus, sichert Änderungen und löscht die Stände mit dem Dokument.
 *
 * <p>Die Schritte haben eigene Transaktionen ({@link TransactionTemplate}), weil Dateien verdrängter Stände erst nach
 * dem Commit verschwinden dürfen: {@link #raeumeAuf} sperrt dafür noch einmal und löscht nur, was laut Datenbank frei
 * ist. Ein Aufräumen direkt nach dem Commit ohne Sperre könnte den Stand treffen, den ein anderer Aufruf dort gerade
 * ablegt.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StaendeVerwaltung {

    private final Planungsdokumente planungsdokumente;
    private final StaendeSperre sperre;
    private final StandSicherung sicherung;
    private final StaendeAblage ablage;
    private final DateiStaendeRepository koepfe;
    private final DateiStandRepository staende;
    private final TransactionTemplate transaktion;

    /** Ein- oder ausschalten; mehrfach dasselbe zu wählen ändert nichts. */
    public void schalte(String dateiname, boolean aktiv) {
        String name = planungsdokumente.finde(dateiname).dateiname();
        if (!Dateiart.hatStaende(name)) {
            throw new UngueltigeEingabeException(
                    "Frühere Stände gibt es nur bei Excel-, HiCAD- und Tenado-Dateien.");
        }
        if (aktiv) {
            schalteEin(name);
        } else {
            schalteAus(name);
        }
    }

    private void schalteEin(String name) {
        legeKopfAn(name);
        transaktion.executeWithoutResult(status -> {
            DateiStaende kopf = sperre.sperre(name).orElseThrow(StaendeFehler::dateiUnbekannt);
            planungsdokumente.finde(name); // Während des Wartens kann das Dokument gelöscht worden sein
            if (!kopf.isAktiv()) {
                kopf.setAktiv(true);
                sicherung.sichere(kopf, DateiStandAnlass.EINGESCHALTET, null).sonstFehler();
            }
        });
    }

    /** Eigene kurze Transaktion: Ein gleichzeitiger zweiter Aufruf wartet so nicht, bis eine große Datei kopiert ist. */
    private void legeKopfAn(String name) {
        if (koepfe.existsByDateiname(name)) {
            return;
        }
        try {
            transaktion.executeWithoutResult(status -> {
                DateiStaende kopf = new DateiStaende();
                kopf.setDateiname(name);
                koepfe.saveAndFlush(kopf);
            });
        } catch (DataIntegrityViolationException e) {
            log.debug("Datei-Stände wurden gerade gleichzeitig angelegt");
        }
    }

    private void schalteAus(String name) {
        transaktion.executeWithoutResult(status -> sperre.sperre(name).ifPresent(kopf -> {
            staende.loescheAlle(kopf.getId());
            kopf.setAktiv(false);
            kopf.setGeprueftGroesse(null);
            kopf.setGeprueftGeaendertAm(null);
            kopf.setLetzterFehler(null);
        }));
        raeumeAuf(name);
    }

    /** Für die Hintergrundprüfung: sichert den aktuellen Inhalt, wenn das Aufheben noch eingeschaltet ist. */
    StandSicherung.Ergebnis sichereAenderung(String name) {
        StandSicherung.Ergebnis ergebnis = transaktion.execute(status -> sperre.sperre(name)
                .filter(DateiStaende::isAktiv)
                .map(kopf -> sicherung.sichere(kopf, DateiStandAnlass.GEAENDERT, null))
                .orElse(StandSicherung.Ergebnis.UNVERAENDERT));
        if (ergebnis == StandSicherung.Ergebnis.GESICHERT) {
            raeumeAuf(name);
        }
        return ergebnis;
    }

    /** Vermerkt, warum gerade nicht gesichert wird; {@code null}, wenn wieder alles in Ordnung ist. */
    void merkeFehler(String name, DateiStaendeFehler fehler) {
        transaktion.executeWithoutResult(status -> sperre.sperre(name).filter(DateiStaende::isAktiv)
                .ifPresent(kopf -> kopf.setLetzterFehler(fehler)));
    }

    /**
     * Löscht alle Stände, wenn das Dokument gelöscht wird, in der Transaktion des Aufrufers; die Dateien verschwinden
     * erst nach deren Commit. Nicht aufrufen, wenn das Dokument nur von der Anfrage zum Projekt wandert.
     */
    public void loescheMitDokument(String name) {
        sperre.sperre(name).ifPresent(kopf -> {
            staende.loescheAlle(kopf.getId());
            koepfe.delete(kopf);
            koepfe.flush();
            Long id = kopf.getId();
            NachCommit.ausfuehren(() -> loescheDateien(name, Set.of(), id));
        });
    }

    /** Löscht Dateien, die laut Datenbank zu keinem Stand mehr gehören. Scheitert es, holt es {@link StaendeAufraeumung} nach. */
    void raeumeAuf(String name) {
        try {
            transaktion.executeWithoutResult(status -> sperre.sperre(name).ifPresent(kopf -> {
                Set<Integer> belegt = staende.findByDateiStaendeIdOrderByIdDesc(kopf.getId()).stream()
                        .map(DateiStand::getPlatz).collect(Collectors.toSet());
                loescheDateien(name, belegt, kopf.getId());
            }));
        } catch (RuntimeException e) {
            log.warn("Alte Stände noch nicht aufgeräumt: {}", e.getClass().getSimpleName());
        }
    }

    private void loescheDateien(String name, Set<Integer> belegt, Long id) {
        try {
            ablage.raeumeAuf(name, belegt);
        } catch (IOException | RuntimeException e) {
            log.warn("Alte Dateien zu Datei-Stände {} nicht gelöscht: {}", id, e.getClass().getSimpleName());
        }
    }
}
