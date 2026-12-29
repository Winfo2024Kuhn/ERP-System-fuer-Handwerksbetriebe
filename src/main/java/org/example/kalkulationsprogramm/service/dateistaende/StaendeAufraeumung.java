package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.domain.DateiStaende;
import org.example.kalkulationsprogramm.repository.DateiStaendeRepository;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Entfernt kurz nach dem Start und dann täglich, was nach einem Absturz oder einer gesperrten Datei übrig blieb:
 * Stände ohne Dokument und Dateien ohne Stand. Fasst nur die sechs Plätze und die Zwischendatei unter
 * {@code <file.upload-dir>/staende/} an.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class StaendeAufraeumung {

    private static final int SEITE = 200;

    private final Planungsdokumente planungsdokumente;
    private final StaendeVerwaltung verwaltung;
    private final StaendeSperre sperre;
    private final StaendeAblage ablage;
    private final DateiStaendeRepository koepfe;
    private final TransactionTemplate transaktion;

    @Scheduled(initialDelay = 5, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void raeumeAuf() {
        if (planungsdokumente.keineVorhanden()) {
            return; // Umzug oder Rückspielen: Die Uploads sind schon da, die Datenbank kommt noch
        }
        entferneStaendeOhneDokument();
        try {
            for (String dateiname : ablage.dateinamen()) {
                if (koepfe.existsByDateiname(dateiname)) {
                    verwaltung.raeumeAuf(dateiname);
                } else {
                    versuche(() -> loescheOrdnerOhneKopf(dateiname));
                }
            }
        } catch (IOException e) {
            log.warn("Ordner der Datei-Stände nicht lesbar: {}", e.getClass().getSimpleName());
        }
    }

    /** Bleibt übrig, wenn ein Dokument im selben Moment gelöscht wurde, in dem jemand das Aufheben einschaltete. */
    private void entferneStaendeOhneDokument() {
        long nachId = 0;
        List<DateiStaende> seite;
        do {
            seite = koepfe.findByIdGreaterThanOrderById(nachId, Limit.of(SEITE));
            for (DateiStaende kopf : seite) {
                nachId = kopf.getId();
                String name = kopf.getDateiname();
                if (!planungsdokumente.gibtEs(name)) {
                    versuche(() -> transaktion.executeWithoutResult(status -> verwaltung.loescheMitDokument(name)));
                }
            }
        } while (seite.size() == SEITE);
    }

    /**
     * Ohne Kopfsatz gibt es nichts zu sperren. Deshalb legt der Lauf ihn vorübergehend an: Ein gleichzeitiges
     * Einschalten wartet an der eindeutigen Spalte, bis gelöscht ist. War es schneller, scheitert das Anlegen hier
     * und es wird nichts gelöscht. Am Ende rollt die Transaktion zurück, der Kopfsatz bleibt also nie stehen.
     */
    private void loescheOrdnerOhneKopf(String dateiname) {
        transaktion.executeWithoutResult(status -> {
            status.setRollbackOnly();
            if (sperre.sperre(dateiname).isPresent()) {
                return;
            }
            DateiStaende platzhalter = new DateiStaende();
            platzhalter.setDateiname(dateiname);
            koepfe.saveAndFlush(platzhalter);
            try {
                ablage.raeumeAuf(dateiname, Set.of());
            } catch (IOException e) {
                log.warn("Alte Dateien ohne Datei-Stand nicht gelöscht: {}", e.getClass().getSimpleName());
            }
        });
    }

    private static void versuche(Runnable schritt) {
        try {
            schritt.run();
        } catch (RuntimeException e) {
            // Beim nächsten Lauf noch einmal; der Text kann den Dateinamen enthalten.
            log.warn("Datei-Stände nicht aufgeräumt: {}", e.getClass().getSimpleName());
        }
    }
}
