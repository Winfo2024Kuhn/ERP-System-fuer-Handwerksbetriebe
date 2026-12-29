package org.example.kalkulationsprogramm.service.scan;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.BelegKiAnalyseStatus;
import org.example.kalkulationsprogramm.domain.BelegPosition;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.service.BelegPositionenLeser;
import org.example.kalkulationsprogramm.service.BelegSplitService;
import org.example.kalkulationsprogramm.service.beleg.BelegUpload;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Liest die Posten eines Kassenbons nach, wenn der Mitarbeiter am Handy erst nach dem Scan „nur Teile“ wählt. Die KI
 * läuft außerhalb der Transaktion, damit der Beleg nicht minutenlang gesperrt ist.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScanPositionenNachlesen {

    private final BelegRepository belege;
    private final BelegUpload upload;
    private final BelegPositionenLeser leser;
    private final BelegSplitService aufteilung;
    private final TransactionTemplate transaktion;

    @Async
    public void lies(Long belegId) {
        Beleg stand = belege.findById(belegId).orElse(null);
        if (stand == null) {
            return;
        }
        // Auch ohne Positionen speichern: Sonst bliebe der Scan auf „wird gelesen“ stehen.
        speichere(belegId, stand.getKiGestartetAm(), wartetAufPositionen(stand) ? frageKi(stand) : List.of());
    }

    private List<BelegPosition> frageKi(Beleg beleg) {
        try {
            return leser.lies(upload.dateiPfad(beleg), beleg.getMimeType()).orElse(List.of());
        } catch (Exception e) {
            log.warn("Positionen zu Beleg {} nicht gelesen: {}", beleg.getId(), e.getClass().getSimpleName());
            return List.of();
        }
    }

    private void speichere(Long belegId, LocalDateTime gestartet, List<BelegPosition> gelesen) {
        transaktion.executeWithoutResult(s -> {
            Beleg beleg = belege.findByIdZumAendern(belegId).orElse(null);
            if (beleg == null || !ScanStand.leseVorgangOffen(beleg) || !Objects.equals(gestartet, beleg.getKiGestartetAm())) {
                return; // inzwischen von Hand weitergemacht
            }
            if (wartetAufPositionen(beleg) && !gelesen.isEmpty()) {
                aufteilung.speicherePositionen(beleg, gelesen);
            }
            beendeLesen(beleg);
        });
    }

    /** Das Büro kann den Beleg währenddessen prüfen, festschreiben oder ganz der Firma zuordnen. */
    private static boolean wartetAufPositionen(Beleg beleg) {
        return ScanStand.leseVorgangOffen(beleg) && beleg.getStatus() == BelegStatus.NEU && !beleg.istFestgeschrieben()
                && beleg.getAufteilungsModus() == BelegAufteilungsModus.TEILWEISE;
    }

    /** Schließt einen offenen Lesevorgang ab: gelesen, wenn die KI schon einmal etwas geliefert hat. */
    static void beendeLesen(Beleg beleg) {
        if (!ScanStand.leseVorgangOffen(beleg)) {
            return;
        }
        boolean gelesen = beleg.getKiExtraktionJson() != null;
        beleg.setKiAnalyseStatus(gelesen ? BelegKiAnalyseStatus.DONE : BelegKiAnalyseStatus.FAILED);
        beleg.setKiFehlerText(gelesen ? null : "Nicht automatisch ausgelesen");
    }
}
