package org.example.kalkulationsprogramm.service.bestelluebersicht;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Trägt in die Belege der Bestellübersicht ein, wie viele Artikel jeder hat („4 Artikel“). */
@Component
@RequiredArgsConstructor
public class PositionenZaehler {

    /** PostgreSQL nimmt höchstens 65 535 Werte je Abfrage; mehr Belege gibt es nur in Ausnahmefällen. */
    private static final int BLOCK = 10_000;

    private final LieferantDokumentPositionRepository positionRepository;

    /** Eine Abfrage für alle Belege, nicht eine je Beleg. Ohne Positionen steht danach 0. */
    public void trageEin(Collection<DokumentRef> belege) {
        List<Long> ids = belege.stream().map(b -> b.id).distinct().toList();
        Map<Long, Integer> anzahl = new HashMap<>();
        for (int i = 0; i < ids.size(); i += BLOCK) {
            positionRepository.zaehleJeDokument(ids.subList(i, Math.min(i + BLOCK, ids.size())))
                    .forEach(z -> anzahl.put(z.getDokumentId(), Math.toIntExact(z.getAnzahl())));
        }
        belege.forEach(b -> b.positionenAnzahl = anzahl.getOrDefault(b.id, 0));
    }
}
