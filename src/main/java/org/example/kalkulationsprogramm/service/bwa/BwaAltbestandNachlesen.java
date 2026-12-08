package org.example.kalkulationsprogramm.service.bwa;

import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Liest BWAs aus der Zeit vor dem lokalen Lesen einmal nach – <b>nur lokal, nie per KI</b>
 * (Altbestand nach Migration V451: {@code lese_quelle IS NULL} und noch kein Leseversuch; nach V462
 * zusätzlich Auswertungen, um das „Ergebnis vor Steuern“ nachzutragen).
 *
 * <p>Läuft kurz nach dem Start im Hintergrund in kleinen Blöcken, jede BWA in eigener Transaktion.
 * Idempotent: Jede angefasste BWA bekommt ein {@code analyseDatum} und wird danach nie wieder
 * ausgewählt – auch wenn nichts gelesen werden konnte oder ein Fehler auftrat (Fehler nur mit ID
 * im Log, ohne Inhalt). Fehlt die Datei, entscheidet der Dateiname über die Art. Vorbild:
 * {@code EmailSuchtextNachpflege}.</p>
 */
@Slf4j
@Service
public class BwaAltbestandNachlesen {

    private static final int MAX_BLOECKE_JE_LAUF = 1_000;

    private final BwaUploadRepository uploads;
    private final BwaDateiZugriff dateien;
    private final BwaLeseService leseService;
    private final TransactionTemplate transaktion;
    private final boolean aktiv;
    private final int blockGroesse;

    public BwaAltbestandNachlesen(BwaUploadRepository uploads, BwaDateiZugriff dateien, BwaLeseService leseService,
            PlatformTransactionManager transaktionen,
            @Value("${bwa.nachlesen.aktiv:true}") boolean aktiv,
            @Value("${bwa.nachlesen.block:10}") int blockGroesse) {
        this.uploads = uploads;
        this.dateien = dateien;
        this.leseService = leseService;
        this.transaktion = new TransactionTemplate(transaktionen);
        this.aktiv = aktiv;
        this.blockGroesse = Math.max(1, blockGroesse);
    }

    /** Hintergrund-Lauf nach dem Start; danach selten, findet dann meist nichts mehr. */
    @Scheduled(initialDelayString = "${bwa.nachlesen.start-ms:90000}",
            fixedDelayString = "${bwa.nachlesen.abstand-ms:21600000}")
    public void geplant() {
        if (!aktiv) {
            return;
        }
        try {
            nachlesen();
        } catch (RuntimeException e) {
            log.warn("[BWA] Nachlesen abgebrochen, nächster Versuch beim nächsten Lauf: {}",
                    e.getClass().getSimpleName());
        }
    }

    /** Liest alle offenen BWAs; Anzahl der BWAs, die ohne Fehler gelesen wurden. */
    public int nachlesen() {
        int gelesen = 0;
        List<Long> vorher = List.of();
        for (int block = 0; block < MAX_BLOECKE_JE_LAUF; block++) {
            if (Thread.currentThread().isInterrupted()) {
                break;
            }
            List<Long> ids = uploads.findIdsZumNachlesen(PageRequest.of(0, blockGroesse));
            if (ids.isEmpty() || ids.equals(vorher)) {
                break;
            }
            for (Long id : ids) {
                if (Boolean.TRUE.equals(transaktion.execute(status -> liesEine(id)))) {
                    gelesen++;
                }
            }
            if (ids.size() < blockGroesse) {
                break;
            }
            vorher = ids;
        }
        if (gelesen > 0) {
            log.info("[BWA] Altbestand nachgelesen: {} BWAs", gelesen);
        }
        return gelesen;
    }

    private boolean liesEine(Long id) {
        Optional<BwaUpload> gefunden = uploads.findMitPositionen(id);
        if (gefunden.isEmpty()) {
            return false;
        }
        BwaUpload bwa = gefunden.get();
        boolean ok = false;
        Optional<byte[]> inhalt = dateien.lies(bwa);
        if (inhalt.isEmpty()) {
            if (bwa.getDokumentArt() == null || bwa.getDokumentArt() == BwaDokumentArt.UNBEKANNT) {
                bwa.setDokumentArt(SummenSaldenTextLeser.artAusDateiname(bwa.getOriginalDateiname()));
            }
        } else {
            try {
                leseService.lies(bwa, inhalt.get(), false);
                ok = true;
            } catch (RuntimeException e) {
                log.warn("[BWA] {} ließ sich nicht nachlesen ({})", id, e.getClass().getSimpleName());
            }
        }
        if (bwa.getAnalyseDatum() == null) {
            bwa.setAnalyseDatum(LocalDateTime.now());
        }
        uploads.save(bwa);
        return ok;
    }
}
