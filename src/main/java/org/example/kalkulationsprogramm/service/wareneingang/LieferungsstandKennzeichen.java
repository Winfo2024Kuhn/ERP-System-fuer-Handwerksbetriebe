package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.repository.LieferungStandRepository;
import org.springframework.stereotype.Component;

/** Trägt in die Lieferscheine der Bestellübersicht ein, wie es um die Lieferung steht („Reklamation offen“). */
@Component
@RequiredArgsConstructor
public class LieferungsstandKennzeichen {

    private final LieferungStandRepository lieferungen;
    private final WareneingangEinstellung einstellung;

    /** Eine Abfrage für alle Belege, ohne Lieferscheine keine. Andere Belege behalten {@code null}. */
    public void trageEin(Collection<DokumentRef> belege) {
        List<DokumentRef> lieferscheine = belege.stream().filter(b -> b.typ == LieferantDokumentTyp.LIEFERSCHEIN)
                .toList();
        if (lieferscheine.isEmpty()) {
            return;
        }
        Map<Long, Integer> raenge = InBloecken.lade(lieferscheine.stream().map(b -> b.id).toList(),
                lieferungen::staende).stream().collect(Collectors.toMap(LieferungStandRepository.Stand::lieferungId,
                LieferungStandRepository.Stand::rang));
        boolean erweitert = einstellung.istErweitert();
        lieferscheine.forEach(b -> {
            Integer rang = raenge.get(b.id);
            b.lieferungStand = rang == null ? null : LieferungStand.von(rang, erweitert);
        });
    }
}
