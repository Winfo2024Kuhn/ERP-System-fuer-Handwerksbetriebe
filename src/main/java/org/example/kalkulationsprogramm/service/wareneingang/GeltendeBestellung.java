package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.LieferantDokumentErsetzungRepository;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.service.fassung.Fassungen;
import org.example.kalkulationsprogramm.service.fassung.Fassungen.Beleg;
import org.example.kalkulationsprogramm.service.fassung.Fassungen.Nachfolger;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Zu welcher Bestellung gehört ein Lieferschein? Wurde die Auftragsbestätigung geändert, zählt die geltende, auch wenn
 * der Lieferschein noch an einer alten Fassung hängt. Welche gilt, entscheidet {@link Fassungen}.
 */
@Component
@RequiredArgsConstructor
class GeltendeBestellung {

    private final LieferungRepository lieferungen;
    private final LieferantDokumentErsetzungRepository ersetzungen;

    /** @param fassungen alle Fassungen dieser Bestellung, auch die geltende */
    record Bestellung(LieferantDokument geltende, List<LieferantDokument> fassungen) {
    }

    /** Leer, wenn keine oder mehr als eine Bestellung am Lieferschein hängt. */
    Optional<Bestellung> zu(Long lieferungId) {
        List<LieferantDokument> direkt = verknuepfteAbs(lieferungId);
        Map<Long, LieferantDokument> alle = mitVerknuepften(direkt);
        return entscheide(direkt.stream().map(LieferantDokument::getId).toList(),
                alle.values().stream().map(Beleg::von).toList(), ersetzungen.bestaetigte(alle.keySet()))
                .map(auswahl -> new Bestellung(alle.get(auswahl.geltende()),
                        auswahl.fassungen().stream().map(alle::get).toList()));
    }

    /** @param fassungen IDs aller Fassungen, auch der geltenden, in der Reihenfolge der Kette */
    record Auswahl(Long geltende, Set<Long> fassungen) {
    }

    /**
     * Die Regel ohne Datenbank, für einzelne Lieferungen und für ganze Listen dieselbe.
     *
     * @param direkt     die ABs unmittelbar am Dokument
     * @param kette      diese und alle, die über andere ABs mit ihnen verbunden sind
     * @param bestaetigt bestätigte Ersetzungen, alt → neu
     */
    static Optional<Auswahl> entscheide(Collection<Long> direkt, Collection<Beleg> kette, Map<Long, Long> bestaetigt) {
        Map<Long, Nachfolger> nachfolger = Fassungen.nachfolger(kette, bestaetigt);
        List<Long> geltende = direkt.stream().map(id -> Fassungen.geltende(id, nachfolger)).distinct().toList();
        if (geltende.size() != 1) {
            return Optional.empty();
        }
        Long id = geltende.getFirst();
        return Optional.of(new Auswahl(id, kette.stream().map(Beleg::id)
                .filter(b -> id.equals(Fassungen.geltende(b, nachfolger)))
                .collect(Collectors.toCollection(LinkedHashSet::new))));
    }

    /** Die ABs selbst und alle, die über andere ABs mit ihnen verbunden sind. */
    private Map<Long, LieferantDokument> mitVerknuepften(List<LieferantDokument> direkt) {
        Map<Long, LieferantDokument> alle = new LinkedHashMap<>();
        Deque<LieferantDokument> offen = new ArrayDeque<>(direkt);
        while (!offen.isEmpty()) {
            LieferantDokument ab = offen.poll();
            if (alle.putIfAbsent(ab.getId(), ab) == null) {
                offen.addAll(verknuepfteAbs(ab.getId()));
            }
        }
        return alle;
    }

    private List<LieferantDokument> verknuepfteAbs(Long dokumentId) {
        return lieferungen.findeVerknuepfte(dokumentId, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
    }
}
