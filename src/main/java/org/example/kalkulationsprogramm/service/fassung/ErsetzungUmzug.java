package org.example.kalkulationsprogramm.service.fassung;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Ein doppelter Beleg wird gelöscht: Die Antworten „neue Version“ und „beide gelten“ ziehen vorher auf den bleibenden
 * Beleg um. Sonst löschte die Datenbank sie mit, und die alte AB zählte wieder.
 */
@Component
@RequiredArgsConstructor
public class ErsetzungUmzug {

    private final LieferantDokumentErsetzungRepository ersetzungen;

    /** In der Transaktion des Zusammenführens. Hat der bleibende Beleg schon eine eigene Antwort, gilt sie. */
    public void zieheUm(Long doppelId, Long bleibendId) {
        List<LieferantDokumentErsetzung> alle = ersetzungen.findeZuDokumenten(Set.of(doppelId, bleibendId));
        List<LieferantDokumentErsetzung> amBleibenden = new ArrayList<>(alle.stream()
                .filter(e -> !betrifft(e, doppelId)).toList());
        for (LieferantDokumentErsetzung e : alle) {
            if (!betrifft(e, doppelId)) {
                continue;
            }
            Long neu = doppelId.equals(e.getNeuDokumentId()) ? bleibendId : e.getNeuDokumentId();
            Long alt = doppelId.equals(e.getAltDokumentId()) ? bleibendId : e.getAltDokumentId();
            if (neu.equals(alt) || amBleibenden.stream().anyMatch(v -> stoertSich(v, neu, alt, e.getEntscheidung()))) {
                ersetzungen.delete(e);
                continue;
            }
            e.setNeuDokumentId(neu);
            e.setAltDokumentId(alt);
            amBleibenden.add(e);
        }
        ersetzungen.flush();
    }

    private static boolean betrifft(LieferantDokumentErsetzung e, Long id) {
        return id.equals(e.getNeuDokumentId()) || id.equals(e.getAltDokumentId());
    }

    /** Dasselbe Paar, oder die alte AB hätte zwei Nachfolgerinnen. */
    private static boolean stoertSich(LieferantDokumentErsetzung vorhanden, Long neu, Long alt,
            ErsetzungsEntscheidung entscheidung) {
        if (!vorhanden.getAltDokumentId().equals(alt)) {
            return false;
        }
        return vorhanden.getNeuDokumentId().equals(neu) || entscheidung == ErsetzungsEntscheidung.NEUE_VERSION
                && vorhanden.getEntscheidung() == ErsetzungsEntscheidung.NEUE_VERSION;
    }
}
