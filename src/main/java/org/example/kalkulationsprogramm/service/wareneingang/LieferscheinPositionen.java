package org.example.kalkulationsprogramm.service.wareneingang;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionNachtrag;
import org.example.kalkulationsprogramm.util.NachCommit;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;

/**
 * Positionen eines gescannten Lieferscheins für die Kontrolle am Handy: zuerst aus der schon vorhandenen KI-Antwort,
 * nur wenn darin keine stehen liest die KI im Hintergrund nach. Ist die Kontrolle ausgeschaltet, passiert nichts.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LieferscheinPositionen {

    private final WareneingangEinstellung einstellung;
    private final LieferantDokumentPositionNachtrag nachtrag;
    private final LieferscheinNachlesen nachlesen;
    private final LaufendesNachlesen laufend;

    /** In der Transaktion, in der das Dokument samt Geschäftsdaten angelegt wurde. */
    public void nachAnlage(Beleg beleg, LieferantDokument dokument) {
        if (dokument.getTyp() != LieferantDokumentTyp.LIEFERSCHEIN || !einstellung.istErweitert()) {
            return;
        }
        Long id = dokument.getId();
        if (nachtrag.uebernimm(id) == 0 && istNeu(beleg)) {
            NachCommit.ausfuehren(() -> liesNach(id));
        }
    }

    /** Der Beginn zählt schon, während der Auftrag noch wartet, sonst sähe das Handy kurz „keine Positionen“. */
    private void liesNach(Long dokumentId) {
        laufend.beginne(dokumentId);
        try {
            nachlesen.lies(dokumentId);
        } catch (TaskRejectedException e) {
            // Der Scan ist gespeichert, nur der Hintergrund nimmt nichts mehr an (z. B. beim Herunterfahren).
            laufend.beende(dokumentId);
            log.warn("Positionen von Lieferschein {} nicht gelesen: {}", dokumentId, e.getClass().getSimpleName());
        }
    }

    /** Der Nachlauf holt auch alte Belege in die Kette; für die lohnt kein KI-Aufruf mehr. */
    private static boolean istNeu(Beleg beleg) {
        return beleg.getUploadDatum() != null && !beleg.getUploadDatum().isBefore(LieferungAbfrage.offenSeit());
    }
}
