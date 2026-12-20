package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.repository.PreisUebernahmeBelegRepository;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Einmaliger Nachlauf: uebernimmt die Preise aller gespeicherten Rechnungen, Angebote und
 * Auftragsbestaetigungen, die seit dem 16.08.2026 ({@link #AB}) eingegangen sind. Bis zur Korrektur
 * schrieb der Mail-Weg keinen Preis (siehe {@link PreisUebernahmeNachBelegSpeichern}); die Positionen
 * liegen aber gespeichert vor.
 *
 * <p>Vom aeltesten zum neuesten Belegdatum, damit am Ende der neueste Preis steht; in Bloecken von
 * {@value #BLOCK}, je Beleg eine eigene Transaktion ({@link BelegPreisUebernahme#uebernimm}), kein
 * KI-Aufruf, keine Verbindung nach aussen. Idempotent: ein zweiter Lauf schreibt nichts, weil die
 * Preisuebernahme gleiche Preise und aeltere Belege bremst. Gestartet wird er einmal vom
 * {@code PreisUebernahmeNachlaufRunner}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PreisUebernahmeNachlauf {

    /** Seit dem 16.08.2026 (Commit bca7e89be) hat der Mail-Weg keinen Preis mehr geschrieben. */
    static final LocalDateTime AB = LocalDateTime.of(2026, 8, 16, 0, 0);
    static final int BLOCK = 50;

    private final PreisUebernahmeBelegRepository belege;
    private final BelegPreisUebernahme belegPreisUebernahme;

    /** @return Anzahl neu geschriebener Preisstaende */
    public int laufe() {
        int belegeGesamt = 0;
        int uebernommen = 0;
        for (int seite = 0; ; seite++) {
            List<Long> ids = belege.findeBelegeAb(PreisQuellen.PREIS_TYPEN, AB, PageRequest.of(seite, BLOCK));
            for (Long id : ids) {
                uebernommen += uebernimm(id);
            }
            belegeGesamt += ids.size();
            if (ids.size() < BLOCK) {
                break;
            }
        }
        log.info("[Preis-Nachlauf] {} Belege geprueft, {} Preise uebernommen", belegeGesamt, uebernommen);
        return uebernommen;
    }

    private int uebernimm(Long dokumentId) {
        try {
            PreisUebernahmeService.Ergebnis ergebnis = belegPreisUebernahme.uebernimm(dokumentId, null);
            return ergebnis.uebernommen();
        } catch (RuntimeException e) {
            // Nur ID und Fehlerart: ein kaputter Beleg haelt den Lauf nicht auf.
            log.warn("[Preis-Nachlauf] Beleg {} uebersprungen: {}", dokumentId, e.getClass().getSimpleName());
            return 0;
        }
    }
}
