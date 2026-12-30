package org.example.kalkulationsprogramm.service.fassung;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Trägt in die Belege der Bestellübersicht ein, welche Fassung überholt ist. Eine Abfrage für alle Ketten, nicht je Kette. */
@Component
@RequiredArgsConstructor
public class FassungsKennzeichen {

    private final LieferantDokumentErsetzungRepository ersetzungen;

    /** PostgreSQL nimmt höchstens 65 535 Werte je Abfrage; mehr Belege gibt es nur in Ausnahmefällen. */
    private static final int BLOCK = 10_000;

    /** @return alle Antworten, bei denen ein Beleg dieser Ketten der ältere ist, auch „beide gelten“ */
    public List<LieferantDokumentErsetzung> trageEin(Collection<DokumentenKette> ketten) {
        List<Long> ids = ketten.stream().flatMap(k -> k.dokumente().stream())
                .filter(d -> Fassungen.moeglich(d.typ)).map(d -> d.id).toList();
        List<LieferantDokumentErsetzung> antworten = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += BLOCK) {
            antworten.addAll(ersetzungen.findByAltDokumentIdIn(ids.subList(i, Math.min(i + BLOCK, ids.size()))));
        }
        Map<Long, Long> bestaetigt = LieferantDokumentErsetzungRepository.altZuNeu(antworten);
        ketten.forEach(kette -> trageEin(kette, bestaetigt));
        return antworten;
    }

    private static void trageEin(DokumentenKette kette, Map<Long, Long> bestaetigt) {
        var nachfolger = Fassungen.nachfolger(kette.dokumente().stream().map(Fassungen.Beleg::von).toList(), bestaetigt);
        kette.dokumente().forEach(d -> {
            var neu = nachfolger.get(d.id);
            d.ersetztDurchId = neu == null ? null : neu.id();
            d.ersetzungBestaetigt = neu != null && neu.bestaetigt();
        });
    }
}
