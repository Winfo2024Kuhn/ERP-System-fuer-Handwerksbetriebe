package org.example.kalkulationsprogramm.service.fassung;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.FassungKandidaten;
import org.example.kalkulationsprogramm.dto.Bestellung.FassungKandidaten.Kandidat;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBau;
import org.example.kalkulationsprogramm.service.bestelluebersicht.PositionenZaehler;
import org.example.kalkulationsprogramm.service.fassung.FassungsVergleich.Stand;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * „Neue Version festlegen“: Zu einer neuen Auftragsbestätigung die ältere von Hand suchen, die sie ersetzt. Geblättert
 * wird in der Datenbank.
 */
@Service
@RequiredArgsConstructor
public class FassungKandidatenService {

    private final LieferantDokumentRepository dokumente;
    private final NummernPruefung artikel;
    private final PositionenZaehler positionenZaehler;

    /**
     * @param neuId die neue Auftragsbestätigung; die Treffer sind die älteren
     * @param suche Teil der Nummer; {@code null} = alle
     */
    @Transactional(readOnly = true)
    public FassungKandidaten suche(Long neuId, String suche, Pageable seite) {
        LieferantDokument neu = dokumente.findById(neuId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Den Beleg gibt es nicht mehr."));
        if (neu.getTyp() != LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG || neu.getLieferant() == null) {
            throw new UngueltigeEingabeException("Eine neue Version gibt es nur bei Auftragsbestätigungen.");
        }
        // Was die neue schon ersetzt, kann nicht zugleich von ihr ersetzt werden: sonst ein Kreis
        Set<Long> ohne = FassungService.neuere(neu);
        ohne.add(neu.getId());
        Page<Long> ids = dokumente.findeFassungKandidaten(neu.getLieferant().getId(), ohne,
                suche == null ? null : LikeMuster.enthaelt(suche.trim()), seite);
        List<Kandidat> eintraege = ids.isEmpty() ? List.of() : kandidaten(ids.getContent(), neu);
        positionenZaehler.trageEin(eintraege.stream().map(Kandidat::dokument).toList());
        return new FassungKandidaten(eintraege, ids.getTotalElements(), ids.getNumber(), ids.getSize());
    }

    private List<Kandidat> kandidaten(Collection<Long> ids, LieferantDokument neu) {
        Map<Long, LieferantDokument> nachId = dokumente.findFuerBestelluebersicht(ids).stream()
                .collect(Collectors.toMap(LieferantDokument::getId, Function.identity()));
        Set<Long> mitArtikeln = new HashSet<>(ids);
        mitArtikeln.add(neu.getId());
        Map<Long, List<AusgelesenePosition>> positionen = artikel.positionen(mitArtikeln);
        Stand neuerStand = Stand.von(neu, positionen.get(neu.getId()));
        return ids.stream().map(nachId::get).filter(Objects::nonNull)
                .map(alt -> new Kandidat(KettenBau.toDokumentRef(alt),
                        FassungsUnterschiede.texte(neuerStand, Stand.von(alt, positionen.get(alt.getId())))))
                .toList();
    }
}
