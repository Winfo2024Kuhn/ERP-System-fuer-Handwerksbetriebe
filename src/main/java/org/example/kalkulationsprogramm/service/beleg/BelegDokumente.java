package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Welches Lieferanten-Dokument zu einem Beleg gehört: sein eigenes oder, wenn der Scan nur ein vorhandenes Papier
 * wiederholt, dieses. Daran hängt, wo seine Kosten zählen.
 */
@Component
@RequiredArgsConstructor
public class BelegDokumente {

    private final LieferantDokumentRepository dokumente;
    private final DoppelSuche doppel;

    /** @param doppel vorhandenes Dokument desselben Papiers; nur gesetzt, wenn der Beleg selbst keins hat */
    record Stand(LieferantDokument eigenes, LieferantDokument doppel) {

        /**
         * Das Dokument, an dem die Kosten zählen; {@code null}, wenn sie am Beleg zählen. Das eigene und das
         * vorhandene Dokument gelten dabei gleich ({@link #traegtKosten}).
         */
        LieferantDokument mitKosten() {
            LieferantDokument dokument = eigenes != null ? eigenes : doppel;
            return dokument != null && traegtKosten(dokument) ? dokument : null;
        }
    }

    /** Ein Lieferschein trägt selbst keine Kosten, sie zählen weiter am Beleg. */
    static boolean traegtKosten(LieferantDokument dokument) {
        return dokument.getTyp() != LieferantDokumentTyp.LIEFERSCHEIN;
    }

    Stand zu(Beleg beleg) {
        return zu(List.of(beleg)).get(beleg.getId());
    }

    /** @return je Beleg-ID ein Stand, auch ohne Dokument; höchstens drei Abfragen */
    Map<Long, Stand> zu(List<Beleg> belege) {
        Map<Long, LieferantDokument> eigene = dokumente.findByBelegIds(belege.stream().map(Beleg::getId).toList())
                .stream().collect(Collectors.toMap(d -> d.getBeleg().getId(), Function.identity(), (a, b) -> a));
        Map<Long, Long> doppelIds = doppel.findeZuBelegen(
                belege.stream().filter(b -> !eigene.containsKey(b.getId())).toList());
        Map<Long, LieferantDokument> vorhandene = doppelIds.isEmpty() ? Map.of()
                : dokumente.findMitGeschaeftsdatenByIdIn(List.copyOf(doppelIds.values())).stream()
                        .collect(Collectors.toMap(LieferantDokument::getId, Function.identity()));
        Map<Long, Stand> ergebnis = new HashMap<>();
        for (Beleg beleg : belege) {
            Long doppelId = doppelIds.get(beleg.getId());
            ergebnis.put(beleg.getId(), new Stand(eigene.get(beleg.getId()),
                    doppelId == null ? null : vorhandene.get(doppelId)));
        }
        return ergebnis;
    }
}
