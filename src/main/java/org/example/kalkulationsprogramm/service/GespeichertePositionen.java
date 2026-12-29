package org.example.kalkulationsprogramm.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Lädt für den {@link LieferantDokumentAbgleich} die gespeicherten Artikelpositionen der Belege, die
 * keine KI-Antwort haben (E-Rechnungen, von Hand erfasste Belege). Immer gesammelt für viele Belege,
 * nie eine Abfrage je Beleg.
 */
@Component
@RequiredArgsConstructor
public class GespeichertePositionen {

    /** So viele Belege je Abfrage – hält die IN-Liste klein. */
    static final int BLOCK = 500;

    private final LieferantDokumentPositionRepository positionRepository;

    /**
     * Ergänzt {@code ziel} um die Positionen der Belege, die dort noch fehlen. Auch Belege ohne
     * Positionen werden vermerkt (leere Liste), damit niemand sie noch einmal sucht.
     */
    void ergaenze(Stream<LieferantDokument> dokumente, Map<Long, List<AusgelesenePosition>> ziel) {
        List<Long> fehlend = dokumente.filter(Objects::nonNull)
                .map(LieferantDokument::getGeschaeftsdaten)
                .filter(GespeichertePositionen::hatKeineKiAntwort)
                .map(LieferantGeschaeftsdokument::getId)
                .filter(id -> id != null && !ziel.containsKey(id))
                .distinct()
                .toList();
        for (int von = 0; von < fehlend.size(); von += BLOCK) {
            List<Long> ids = fehlend.subList(von, Math.min(von + BLOCK, fehlend.size()));
            ids.forEach(id -> ziel.put(id, new ArrayList<>()));
            positionRepository.findeFuerVergleich(ids)
                    .forEach(p -> ziel.get(p.geschaeftsdokumentId()).add(p.alsAusgelesen()));
        }
    }

    private static boolean hatKeineKiAntwort(LieferantGeschaeftsdokument gd) {
        return gd != null && (gd.getAiRawJson() == null || gd.getAiRawJson().isBlank());
    }
}
