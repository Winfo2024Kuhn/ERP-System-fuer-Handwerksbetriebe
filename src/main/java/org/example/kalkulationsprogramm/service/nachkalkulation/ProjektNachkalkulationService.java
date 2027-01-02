package org.example.kalkulationsprogramm.service.nachkalkulation;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.ArtikelInProjekt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.ArtikelInProjektRepository;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.KundenabzugJeProjekt;
import org.example.kalkulationsprogramm.repository.KundenabzugRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantenanteilZeile;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.steuer.Nettopreise;
import org.example.kalkulationsprogramm.service.steuer.ProjektNettopreise;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Einziger Weg zum Ergebnis eines Projekts. Lädt Nettopreise, Lagerware, Lieferantenanteile und Kundenabzüge gesammelt
 * für alle Projekte (je eine Abfrage) und rechnet mit {@link ProjektErgebnisRechnung}. Speichert nichts.
 */
@Service
@RequiredArgsConstructor
public class ProjektNachkalkulationService {

    private final ProjektRepository projektRepository;
    private final ArtikelInProjektRepository artikelRepository;
    private final LieferantDokumentProjektAnteilRepository anteilRepository;
    private final BelegKostenstellenAnteilRepository belegAnteilRepository;
    private final Nettopreise nettopreise;
    private final KundenabzugRepository kundenabzugRepository;

    /** Leer, wenn es das Projekt nicht gibt. */
    @Transactional(readOnly = true)
    public Optional<ProjektErgebnis> fuerProjekt(Long projektId) {
        return projektRepository.findById(projektId).map(projekt -> fuerProjekte(List.of(projekt)).get(projektId));
    }

    /**
     * Ergebnis je Projekt-ID; Projekte ohne ID und doppelte werden übergangen. Zeitbuchungen und Handeinträge
     * lädt Hibernate nach, die Projekte müssen deshalb aus der laufenden Transaktion stammen.
     */
    @Transactional(readOnly = true)
    public Map<Long, ProjektErgebnis> fuerProjekte(Collection<Projekt> projekte) {
        Map<Long, Projekt> jeId = new LinkedHashMap<>();
        projekte.stream().filter(p -> p != null && p.getId() != null).forEach(p -> jeId.put(p.getId(), p));
        if (jeId.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = List.copyOf(jeId.keySet());
        ProjektNettopreise netto = nettopreise.fuerProjekte(ids);
        Map<Long, List<ArtikelInProjekt>> artikel = artikelRepository.findLagerartikelJeProjekt(ids).stream()
                .collect(Collectors.groupingBy(a -> a.getProjekt().getId()));
        Map<Long, List<LieferantenanteilZeile>> anteile = Stream.concat(
                        anteilRepository.findLieferantenanteileJeProjekt(ids).stream(),
                        belegAnteilRepository.findBeleganteileJeProjekt(ids).stream())
                .collect(Collectors.groupingBy(LieferantenanteilZeile::projektId));
        Map<Long, BigDecimal> abzuege = kundenabzugRepository.summeJeProjekt(ids).stream()
                .collect(Collectors.toMap(KundenabzugJeProjekt::projektId, KundenabzugJeProjekt::netto));

        Map<Long, ProjektErgebnis> ergebnisse = new LinkedHashMap<>();
        jeId.forEach((id, projekt) -> ergebnisse.put(id, ProjektErgebnisRechnung.berechne(projekt,
                netto.fuer(id, projekt.getBruttoPreis()), artikel.get(id), anteile.get(id),
                abzuege.get(id))));
        return ergebnisse;
    }
}
