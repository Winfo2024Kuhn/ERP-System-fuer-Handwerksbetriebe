package org.example.kalkulationsprogramm.service.bestelluebersicht;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.KettenAbschluss;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Kette;
import org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Mitglied;
import org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Verknuepfung;
import org.example.kalkulationsprogramm.service.fassung.FassungsKennzeichen;
import org.example.kalkulationsprogramm.service.wareneingang.LieferungsstandKennzeichen;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Reiter „Vergangene“ der Bestellübersicht: fertige und abgelegte Ketten seitenweise. Bilden, einordnen, filtern und
 * sortieren macht die Datenbank; hier werden nur die Dokumente der einen Seite geladen – mit einer festen Zahl von
 * Abfragen, egal wie viele Ketten die Seite hat. Offene Bestellungen liefert {@code BestellungsUebersichtService}.
 */
@Service
@RequiredArgsConstructor
public class VergangeneBestellungenService {

    private final LieferantDokumentRepository dokumentRepository;
    private final LieferantDokumentProjektAnteilRepository projektAnteilRepository;
    private final PositionenZaehler positionenZaehler;
    private final LieferungsstandKennzeichen lieferungsstand;
    private final FassungsKennzeichen fassungsKennzeichen;

    /**
     * Eine Seite vergangener Ketten, neueste zuerst. Löscht jemand währenddessen Belege, fehlen sie in der Antwort;
     * eine Kette ganz ohne Belege fällt weg. {@code gesamt} zählt dann noch den Stand vom Anfang.
     *
     * @param sichtbareTypen Dokumentarten, die der Aufrufer laut Abteilungsrechten sehen darf
     */
    @Transactional(readOnly = true)
    public Seite<DokumentenKette> lade(Set<LieferantDokumentTyp> sichtbareTypen, Filter filter, Pageable seite) {
        Page<Kette> ketten = dokumentRepository.findeVergangeneKetten(filter.fuer(sichtbareTypen), seite);
        Map<Long, List<LieferantDokument>> dokumente = dokumenteJeKette(ketten.getContent(), sichtbareTypen);
        List<Long> alleIds = dokumente.values().stream().flatMap(List::stream).map(LieferantDokument::getId).toList();
        Map<Long, List<Long>> vorgaenger = dokumentRepository.findeVerknuepfungenZwischen(alleIds).stream()
                .collect(Collectors.groupingBy(Verknuepfung::dokumentId,
                        Collectors.mapping(Verknuepfung::verknuepftId, Collectors.toList())));

        List<DokumentenKette> eintraege = ketten.stream().filter(k -> dokumente.containsKey(k.id())).map(k -> KettenBau
                .kette(dokumente.get(k.id()), id -> vorgaenger.getOrDefault(id, List.of()))
                .mitAbschluessen(KettenAbschluss.fuer(k.bezahlt(), k.zugeordnet()))).toList();
        ergaenzeStatus(eintraege.stream().flatMap(k -> k.dokumente().stream()).toList());
        fassungsKennzeichen.trageEin(eintraege);
        return new Seite<>(eintraege, ketten.getTotalElements(), ketten.getNumber(), ketten.getSize());
    }

    /** Nur Ketten, zu denen noch mindestens ein Beleg da ist. */
    private Map<Long, List<LieferantDokument>> dokumenteJeKette(Collection<Kette> ketten,
            Set<LieferantDokumentTyp> sichtbareTypen) {
        List<Mitglied> mitglieder = dokumentRepository.findeKettenMitglieder(
                ketten.stream().map(Kette::id).toList(), sichtbareTypen);
        if (mitglieder.isEmpty()) {
            return Map.of();
        }
        Map<Long, LieferantDokument> nachId = dokumentRepository
                .findFuerBestelluebersicht(mitglieder.stream().map(Mitglied::dokumentId).toList()).stream()
                .collect(Collectors.toMap(LieferantDokument::getId, Function.identity()));
        Map<Long, List<LieferantDokument>> jeKette = new HashMap<>();
        for (Mitglied m : mitglieder) {
            LieferantDokument dokument = nachId.get(m.dokumentId());
            if (dokument != null) {
                jeKette.computeIfAbsent(m.kettenId(), k -> new ArrayList<>()).add(dokument);
            }
        }
        return jeKette;
    }

    private void ergaenzeStatus(List<DokumentRef> belege) {
        if (belege.isEmpty()) {
            return;
        }
        Set<Long> zugeordnet = new HashSet<>(
                projektAnteilRepository.findZugeordneteDokumentIds(belege.stream().map(b -> b.id).toList()));
        belege.forEach(b -> b.zugeordnet = zugeordnet.contains(b.id));
        positionenZaehler.trageEin(belege);
        lieferungsstand.trageEin(belege);
    }

    /**
     * Filter des Reiters; {@code null} = nicht eingrenzen, alle zusammen gelten mit UND.
     *
     * @param suche       wie bei den offenen Bestellungen ({@link BestellungsKettenSuche})
     * @param von         neuestes Datum der Kette ab, einschließlich
     * @param bis         neuestes Datum der Kette bis, einschließlich
     * @param lieferantId Lieferant, unter dem die Kette angezeigt wird
     */
    public record Filter(String suche, LocalDate von, LocalDate bis, Long lieferantId, KettenAbschluss abschluss) {

        public static final Filter OHNE = new Filter(null, null, null, null, null);

        private org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Filter fuer(
                Set<LieferantDokumentTyp> sichtbareTypen) {
            return new org.example.kalkulationsprogramm.repository.VergangeneKettenRepositoryErweiterung.Filter(
                    sichtbareTypen, von, bis, lieferantId, abschluss, BestellungsKettenSuche.suchwoerter(suche));
        }
    }
}
