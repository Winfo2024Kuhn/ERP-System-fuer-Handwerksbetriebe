package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Projekt;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Zeile;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository.DokumentProjekt;
import org.example.kalkulationsprogramm.repository.LieferungStandRepository;
import org.example.kalkulationsprogramm.repository.WareneingangFotoRepository;
import org.springframework.stereotype.Component;

/** Ergänzt die Zeilen der Liste um Projekte und Fotos, für alle Zeilen zusammen. */
@Component
@RequiredArgsConstructor
class LieferungZeilen {

    private final BelegnetzLader lader;
    private final LieferantDokumentProjektAnteilRepository anteile;
    private final WareneingangFotoRepository fotos;

    List<Zeile> aus(List<LieferungStandRepository.Zeile> zeilen, boolean erweitert) {
        if (zeilen.isEmpty()) {
            return List.of();
        }
        List<Long> ids = zeilen.stream().map(LieferungStandRepository.Zeile::id).toList();
        Map<Long, Long> anzahlFotos = fotos.zaehleJeLieferung(ids).stream().collect(Collectors.toMap(
                WareneingangFotoRepository.Anzahl::getLieferungId, WareneingangFotoRepository.Anzahl::getAnzahl));
        Map<Long, List<Projekt>> projekte = projekte(ids);
        return zeilen.stream().map(z -> new Zeile(z.id(), z.lieferantId(), z.lieferantName(), z.nummer(), z.datum(),
                z.eingegangenAm(), LieferungStand.von(z.rang(), erweitert), z.kontrolliertAm(),
                z.kontrolliertAm() == null ? null : z.vorname() + " " + z.nachname(), projekte.get(z.id()),
                anzahlFotos.getOrDefault(z.id(), 0L))).toList();
    }

    private Map<Long, List<Projekt>> projekte(List<Long> lieferungen) {
        Belegnetz netz = lader.zuLieferungen(lieferungen);
        Map<Long, List<Long>> rechnungen = lieferungen.stream()
                .collect(Collectors.toMap(Function.identity(), netz::rechnungenZu));
        Map<Long, List<Projekt>> jeRechnung = InBloecken
                .lade(rechnungen.values().stream().flatMap(Collection::stream).toList(), anteile::findeProjekte)
                .stream().collect(Collectors.groupingBy(DokumentProjekt::getDokumentId, Collectors.mapping(
                        p -> new Projekt(p.getProjektId(), p.getBauvorhaben()), Collectors.toList())));
        return rechnungen.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> List.copyOf(
                e.getValue().stream().map(jeRechnung::get).filter(Objects::nonNull).flatMap(List::stream)
                        .collect(Collectors.toCollection(LinkedHashSet::new)))));
    }
}
