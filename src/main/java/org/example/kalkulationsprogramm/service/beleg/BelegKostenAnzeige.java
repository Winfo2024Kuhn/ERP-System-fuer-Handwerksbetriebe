package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Projekt oder Kostenstelle eines Belegs für die Anzeige, von dort, wo seine Kosten zählen ({@link BelegDokumente}). */
@Component
@RequiredArgsConstructor
public class BelegKostenAnzeige {

    private final BelegKostenstellenAnteilRepository amBeleg;
    private final LieferantDokumentProjektAnteilRepository amDokument;

    private record Ziel(Projekt projekt, Kostenstelle kostenstelle) {
    }

    /** @return je Beleg-ID; nicht zugeordnete fehlen */
    Map<Long, BelegDto.Zuordnung> zuordnungen(List<Beleg> belege, Map<Long, BelegDokumente.Stand> staende) {
        Map<Long, List<BelegKostenstellenAnteil>> belegAnteile = amBeleg
                .findByBelegIds(belege.stream().map(Beleg::getId).toList()).stream()
                .collect(Collectors.groupingBy(a -> a.getBeleg().getId()));
        List<Long> dokumentIds = staende.values().stream().map(BelegDokumente.Stand::mitKosten)
                .filter(Objects::nonNull).map(LieferantDokument::getId).distinct().toList();
        Map<Long, List<LieferantDokumentProjektAnteil>> dokumentAnteile = dokumentIds.isEmpty() ? Map.of()
                : amDokument.findeZuDokumenten(dokumentIds).stream()
                        .collect(Collectors.groupingBy(a -> a.getDokument().getId()));

        Map<Long, BelegDto.Zuordnung> ergebnis = new HashMap<>();
        for (Beleg beleg : belege) {
            LieferantDokument dokument = staende.get(beleg.getId()).mitKosten();
            List<Ziel> ziele = dokument != null
                    ? dokumentAnteile.getOrDefault(dokument.getId(), List.of()).stream()
                            .map(a -> new Ziel(a.getProjekt(), a.getKostenstelle())).toList()
                    : zieleAmBeleg(beleg, belegAnteile.getOrDefault(beleg.getId(), List.of()));
            if (!ziele.isEmpty()) {
                ergebnis.put(beleg.getId(), alsDto(ziele));
            }
        }
        return ergebnis;
    }

    private static List<Ziel> zieleAmBeleg(Beleg beleg, List<BelegKostenstellenAnteil> anteile) {
        if (anteile.isEmpty()) {
            return beleg.getKostenstelle() == null ? List.of() : List.of(new Ziel(null, beleg.getKostenstelle()));
        }
        return anteile.stream().map(a -> new Ziel(a.getProjekt(), a.getKostenstelle())).toList();
    }

    private static BelegDto.Zuordnung alsDto(List<Ziel> ziele) {
        if (ziele.size() > 1) {
            return new BelegDto.Zuordnung(null, null, null, null, ziele.size());
        }
        Projekt projekt = ziele.getFirst().projekt();
        Kostenstelle kostenstelle = ziele.getFirst().kostenstelle();
        return new BelegDto.Zuordnung(projekt == null ? null : projekt.getId(),
                projekt == null ? null : projekt.getBauvorhaben(),
                kostenstelle == null ? null : kostenstelle.getId(),
                kostenstelle == null ? null : kostenstelle.getBezeichnung(), 1);
    }
}
