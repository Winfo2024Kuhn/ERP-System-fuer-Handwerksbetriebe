package org.example.kalkulationsprogramm.service.bestelluebersicht;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

/**
 * Alle Lieferanten-Dokumente, die der Aufrufer sehen darf, einmal geladen und für die Vorschläge sortiert.
 *
 * @param nachId       alle Dokumente nach ID (auch ausgeblendete)
 * @param jeLieferant  alle Dokumente je Lieferant – das Umfeld, an dem sich Kundennummern von Auftragsnummern
 *                     unterscheiden
 * @param sichtbar     Dokumenttypen, die der Aufrufer sehen darf
 */
public record Dokumentbestand(List<LieferantDokument> alle, Map<Long, LieferantDokument> nachId,
        Map<Long, List<LieferantDokument>> jeLieferant, Set<LieferantDokumentTyp> sichtbar) {

    public static Dokumentbestand von(List<LieferantDokument> dokumente, Set<LieferantDokumentTyp> sichtbareTypen) {
        List<LieferantDokument> alle = dokumente.stream().filter(d -> sichtbareTypen.contains(d.getTyp())).toList();
        Map<Long, LieferantDokument> nachId = new HashMap<>();
        Map<Long, List<LieferantDokument>> jeLieferant = new HashMap<>();
        for (LieferantDokument d : alle) {
            nachId.put(d.getId(), d);
            if (d.getLieferant() != null && d.getLieferant().getId() != null) {
                jeLieferant.computeIfAbsent(d.getLieferant().getId(), k -> new ArrayList<>()).add(d);
            }
        }
        return new Dokumentbestand(alle, nachId, jeLieferant, sichtbareTypen);
    }

    public List<LieferantDokument> dokumenteVon(Long lieferantId) {
        return lieferantId == null ? List.of() : jeLieferant.getOrDefault(lieferantId, List.of());
    }

    public List<LieferantDokument> rechnungenVon(Long lieferantId) {
        return dokumenteVon(lieferantId).stream().filter(d -> d.getTyp() == LieferantDokumentTyp.RECHNUNG).toList();
    }
}
