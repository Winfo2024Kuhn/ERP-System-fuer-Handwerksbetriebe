package org.example.kalkulationsprogramm.service.gutschrift;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftAufteilung.Beleg;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Lädt Anteile und Positionen zu Gutschriften und ihren Rechnungen: zwei Abfragen, egal wie viele es sind. */
@Component
@RequiredArgsConstructor
class GutschriftBelege {

    private final LieferantDokumentProjektAnteilRepository anteile;
    private final LieferantDokumentPositionRepository positionen;

    /** Nach Dokument-ID; jedes Dokument hat Geschäftsdaten. */
    Map<Long, Beleg> lade(Collection<LieferantDokument> dokumente) {
        List<Long> ids = dokumente.stream().map(LieferantDokument::getId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        var jeDokument = anteile.findeZuDokumenten(ids).stream()
                .collect(Collectors.groupingBy(a -> a.getDokument().getId()));
        var zeilen = positionen.findeMitZielen(ids).stream()
                .collect(Collectors.groupingBy(p -> p.getGeschaeftsdokument().getId()));
        return dokumente.stream().map(d -> new Beleg(d, jeDokument.getOrDefault(d.getId(), List.of()),
                        zeilen.getOrDefault(d.getId(), List.of())))
                .collect(Collectors.toMap(b -> b.dokument().getId(), Function.identity(), (a, b) -> a));
    }
}
