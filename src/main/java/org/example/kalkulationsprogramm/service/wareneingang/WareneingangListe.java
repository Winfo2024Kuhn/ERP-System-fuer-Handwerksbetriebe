package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Zahl;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Zeile;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.repository.LieferungStandRepository;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tab „Wareneingang“ im Büro: die Lieferungen seitenweise und die Zahl am Tab. */
@Service
@RequiredArgsConstructor
public class WareneingangListe {

    private static final int ALLE_STAENDE = -1;
    /** Bei „alle“ schaut die Abfrage nicht hin, eine leere Liste mag SQL aber nicht. */
    private static final Set<Long> KEINE_AUSWAHL = Set.of(0L);

    private final WareneingangEinstellung einstellung;
    private final LieferungStandRepository lieferungen;
    private final LieferungRepository offene;
    private final LieferantDokumentProjektAnteilRepository anteile;
    private final BelegnetzLader lader;
    private final LieferungZeilen zeilen;

    /**
     * Ohne Suche und ohne Projekt nur nicht kontrollierte der letzten 60 Tage, wie am Handy.
     *
     * @param stand     {@code null} = alle
     * @param suche     {@code null} oder leer = alle
     * @param projektId {@code null} = alle; ein unbekanntes Projekt ergibt eine leere Seite
     */
    @Transactional(readOnly = true)
    public Seite<Zeile> liste(LieferungStand stand, String suche, Long projektId, Pageable seite) {
        boolean ohneSuche = suche == null || suche.isBlank();
        Collection<Long> auswahl = projektId == null ? KEINE_AUSWAHL : lieferungenFuer(projektId);
        if (auswahl.isEmpty()) {
            return new Seite<>(List.of(), 0, seite.getPageNumber(), seite.getPageSize());
        }
        boolean erweitert = einstellung.istErweitert();
        Page<LieferungStandRepository.Zeile> treffer = lieferungen.finde(erweitert,
                ohneSuche && projektId == null ? LieferungAbfrage.offenSeit() : null,
                stand == null ? ALLE_STAENDE : stand.ordinal(), projektId == null, auswahl,
                ohneSuche ? null : LikeMuster.enthaelt(LieferungAbfrage.gekuerzt(suche.strip())), seite);
        return new Seite<>(zeilen.aus(treffer.getContent(), erweitert), treffer.getTotalElements(),
                treffer.getNumber(), treffer.getSize());
    }

    @Transactional(readOnly = true)
    public Zahl zahl() {
        boolean erweitert = einstellung.istErweitert();
        return new Zahl(lieferungen.zaehleOffeneReklamationen()
                + (erweitert ? offene.zaehleOffene(LieferungAbfrage.offenSeit()) : 0), erweitert);
    }

    private Set<Long> lieferungenFuer(Long projektId) {
        List<Long> rechnungen = anteile.findeRechnungIds(projektId);
        if (rechnungen.isEmpty()) {
            return Set.of();
        }
        Belegnetz netz = lader.zuRechnungen(rechnungen);
        return rechnungen.stream().flatMap(r -> netz.lieferungenZu(r).ids().stream()).collect(Collectors.toSet());
    }
}
