package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Bestellung;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferungRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionNachtrag;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Holt Bestellung, Lieferschein und die übrigen Lieferscheine aus der Kette und lässt sie vergleichen. */
@Slf4j
@Component
@RequiredArgsConstructor
class LieferungsPositionen {

    private final LieferungRepository lieferungen;
    private final GeltendeBestellung geltendeBestellung;
    private final LieferantDokumentRepository dokumente;
    private final LieferantDokumentPositionRepository positionen;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    private final LieferantDokumentPositionNachtrag nachtrag;
    private final TransactionTemplate transaktion;

    /** @param bestellung {@code null}, wenn nicht genau eine Bestellung am Lieferschein hängt */
    record Vergleich(Bestellung bestellung, List<Position> positionen) {
    }

    private record Kette(LieferantDokument lieferschein, LieferantDokument bestellung, List<LieferantDokument> andere) {

        List<LieferantDokument> alle() {
            List<LieferantDokument> alle = new ArrayList<>(andere);
            alle.add(lieferschein);
            if (bestellung != null) {
                alle.add(bestellung);
            }
            return alle;
        }
    }

    /**
     * Übernimmt fehlende Positionen aus der schon gespeicherten KI-Antwort, ohne neue KI-Abfrage. Eigene Transaktion:
     * Danach haben die Zeilen feste IDs, auf die sich die Kontrolle beziehen kann. Kommt ein anderer Vorgang dazwischen,
     * hat der die Positionen gerade gespeichert.
     */
    void stelleBereit(Long lieferungId) {
        try {
            transaktion.executeWithoutResult(s -> uebernimmFehlende(lieferungId));
        } catch (DataIntegrityViolationException | PessimisticLockingFailureException e) {
            log.info("Positionen zu Lieferung {} nicht übernommen: {}", lieferungId, e.getClass().getSimpleName());
        }
    }

    private void uebernimmFehlende(Long lieferungId) {
        Kette kette = kette(lieferungId);
        if (kette == null) {
            return;
        }
        Set<Long> vorhanden = zeilen(kette).keySet();
        List<Long> fehlend = kette.alle().stream().map(LieferantDokument::getGeschaeftsdaten)
                .filter(daten -> daten != null && daten.getAiRawJson() != null && !vorhanden.contains(daten.getId()))
                .map(LieferantGeschaeftsdokument::getId).toList();
        if (!fehlend.isEmpty()) {
            // Nur die Geschäftsdaten, dort hängen die Positionen. Hier schon ein Dokument festzuhalten, liefe der
            // Reihenfolge aller anderen entgegen (siehe sperreZumBereinigen). Inzwischen Gelöschtes fällt heraus.
            geschaeftsdaten.sperreZumBereinigen(fehlend).stream().map(LieferantGeschaeftsdokument::getId)
                    .forEach(nachtrag::uebernimm);
        }
    }

    /** In der Transaktion des Aufrufers. */
    Vergleich vergleiche(Long lieferungId) {
        Kette kette = kette(lieferungId);
        if (kette == null) {
            return new Vergleich(null, List.of());
        }
        Map<Long, List<GespeichertePosition>> zeilen = zeilen(kette);
        LieferantDokument bestellung = kette.bestellung();
        List<Position> ergebnis = LieferungsVergleich.vergleiche(
                bestellung == null ? List.of() : ware(zeilen, bestellung), ware(zeilen, kette.lieferschein()),
                kette.andere().stream().map(d -> ware(zeilen, d)).toList());
        return new Vergleich(bestellung == null ? null : alsBestellung(bestellung.getGeschaeftsdaten()), ergebnis);
    }

    private Kette kette(Long lieferungId) {
        LieferantDokument lieferschein = dokumente.findMitGeschaeftsdatenByIdIn(List.of(lieferungId)).stream()
                .findFirst().orElse(null);
        if (lieferschein == null) {
            return null;
        }
        return geltendeBestellung.zu(lieferungId)
                .map(b -> new Kette(lieferschein, b.geltende(), andere(lieferschein, b.fassungen())))
                .orElseGet(() -> new Kette(lieferschein, null, List.of()));
    }

    /**
     * Auch die Lieferscheine an überholten Fassungen gehören zur Bestellung. Derselbe Lieferschein kommt manchmal
     * doppelt an (Mail und Papier); jede Nummer zählt nur einmal.
     */
    private List<LieferantDokument> andere(LieferantDokument lieferschein, List<LieferantDokument> fassungen) {
        Set<String> nummern = new HashSet<>();
        nummern.add(nummer(lieferschein));
        Set<Long> gesehen = new HashSet<>();
        gesehen.add(lieferschein.getId());
        return fassungen.stream()
                .flatMap(f -> lieferungen.findeVerknuepfte(f.getId(), LieferantDokumentTyp.LIEFERSCHEIN).stream())
                .filter(d -> gesehen.add(d.getId()))
                .filter(d -> nummer(d) == null || nummern.add(nummer(d))).toList();
    }

    private static String nummer(LieferantDokument dokument) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        String nummer = daten == null ? null : daten.getDokumentNummer();
        return nummer == null || nummer.isBlank() ? null : nummer.strip().toLowerCase(Locale.ROOT);
    }

    private Map<Long, List<GespeichertePosition>> zeilen(Kette kette) {
        List<Long> ids = kette.alle().stream().map(LieferantDokument::getId).toList();
        return positionen.findeFuerVergleich(ids).stream().collect(Collectors.groupingBy(
                GespeichertePosition::geschaeftsdokumentId, HashMap::new, Collectors.toList()));
    }

    /** Fracht, Zuschläge und Rabatte kommen nicht auf der Palette an. */
    private static List<GespeichertePosition> ware(Map<Long, List<GespeichertePosition>> zeilen, LieferantDokument d) {
        return zeilen.getOrDefault(d.getId(), List.of()).stream().filter(z -> z.positionsArt() == PositionsArt.WARE)
                .toList();
    }

    private static Bestellung alsBestellung(LieferantGeschaeftsdokument daten) {
        return daten == null ? new Bestellung(null, null)
                : new Bestellung(daten.getDokumentNummer(), daten.getDokumentDatum());
    }
}
