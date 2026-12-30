package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.service.beleg.DoppelSuche;
import org.springframework.stereotype.Component;

/**
 * Welche Lieferung gehört zu einem gescannten Lieferschein? Sein eigenes Dokument, oder das vorhandene, wenn die
 * E-Mail schneller war. Arbeitet für eine ganze Seite mit einer festen Zahl von Abfragen.
 */
@Component
@RequiredArgsConstructor
public class LieferungZuScan {

    private final WareneingangEinstellung einstellung;
    private final LieferantDokumentRepository dokumente;
    private final DoppelSuche doppel;
    private final LieferungRepository lieferungen;

    /**
     * @return je Beleg-ID die Lieferung, die noch jemand kontrollieren muss; Belege ohne eine fehlen. Leer, solange
     *         die Kontrolle ausgeschaltet ist
     */
    public Map<Long, Long> zu(List<Beleg> belege) {
        List<Beleg> lieferscheine = belege.stream()
                .filter(b -> b.getDokumentTyp() == LieferantDokumentTyp.LIEFERSCHEIN && !b.istNichtAngenommen())
                .toList();
        if (lieferscheine.isEmpty() || !einstellung.istErweitert()) {
            return Map.of();
        }
        Map<Long, Long> gefunden = new HashMap<>();
        for (LieferantDokument eigenes : dokumente.findByBelegIds(lieferscheine.stream().map(Beleg::getId).toList())) {
            gefunden.put(eigenes.getBeleg().getId(), eigenes.getId());
        }
        gefunden.putAll(doppel.findeZuBelegen(
                lieferscheine.stream().filter(b -> !gefunden.containsKey(b.getId())).toList()));
        if (gefunden.isEmpty()) {
            return Map.of();
        }
        Set<Long> offen = new HashSet<>(lieferungen.findeOffeneIds(Set.copyOf(gefunden.values())));
        gefunden.values().removeIf(id -> !offen.contains(id));
        return gefunden;
    }
}
