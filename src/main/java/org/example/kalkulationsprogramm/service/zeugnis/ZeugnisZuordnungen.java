package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.dto.LieferbelegPosition;
import org.example.kalkulationsprogramm.repository.LieferbelegPositionRepository;
import org.example.kalkulationsprogramm.service.wareneingang.BelegeZuZeugnissen;
import org.example.kalkulationsprogramm.service.wareneingang.BelegeZuZeugnissen.Belege;
import org.example.kalkulationsprogramm.service.wareneingang.InBloecken;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Entscheidung;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Ergebnis;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Gewaehlt;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Lädt die Belege vieler Zeugnisse und rechnet damit die Zuordnung ihrer Zeilen. Die Zahl der Abfragen hängt nicht
 * von der Zahl der Zeugnisse ab.
 */
@Component
@RequiredArgsConstructor
class ZeugnisZuordnungen {

    private final BelegeZuZeugnissen belegsuche;
    private final LieferbelegPositionRepository positionen;

    Auswertung zuZeugnissen(Collection<Long> dokumentIds) {
        return werteAus(belegsuche.zu(dokumentIds));
    }

    /** Alle Zeugnisse zu diesen Rechnungen. */
    Auswertung zuRechnungen(Collection<Long> rechnungIds) {
        return werteAus(belegsuche.anRechnungen(rechnungIds));
    }

    private Auswertung werteAus(Map<Long, Belege> belege) {
        Set<Long> ids = new HashSet<>();
        belege.values().forEach(b -> {
            ids.addAll(b.lieferscheine());
            ids.addAll(b.rechnungen());
        });
        Map<Long, List<LieferbelegPosition>> jeBeleg = InBloecken.lade(ids, positionen::findeWare).stream()
                .collect(Collectors.groupingBy(LieferbelegPosition::dokumentId));
        // Viele Zeugnisse einer Lieferung haben dieselben Belege; der Abgleich der Belege läuft dann nur einmal.
        Map<Belege, ZeugnisZuordnung> gerechnet = new HashMap<>();
        Map<Long, ZeugnisZuordnung> jeZeugnis = new HashMap<>();
        belege.forEach((id, b) -> jeZeugnis.put(id, gerechnet.computeIfAbsent(b, x -> rechner(x, jeBeleg))));
        return new Auswertung(belege, jeZeugnis);
    }

    private static ZeugnisZuordnung rechner(Belege b, Map<Long, List<LieferbelegPosition>> jeBeleg) {
        boolean unvollstaendig = b.lieferscheine().isEmpty()
                || b.lieferscheine().stream().anyMatch(id -> !jeBeleg.containsKey(id));
        return new ZeugnisZuordnung(positionen(b.lieferscheine(), jeBeleg), unvollstaendig,
                positionen(b.rechnungen(), jeBeleg));
    }

    private static List<LieferbelegPosition> positionen(List<Long> belege, Map<Long, List<LieferbelegPosition>> jeBeleg) {
        return belege.stream().flatMap(id -> jeBeleg.getOrDefault(id, List.of()).stream()).toList();
    }

    /** Fertig geladen, fragt nichts mehr ab. Die Zeilen brauchen ihre gewählten Positionen. */
    record Auswertung(Map<Long, Belege> belege, Map<Long, ZeugnisZuordnung> jeZeugnis) {

        Ergebnis zu(Long dokumentId, ZeugnisZeile zeile) {
            Entscheidung vonHand = zeile.getEntscheidung() == null ? null : new Entscheidung(zeile.getEntscheidung(),
                    zeile.getGewaehlt().stream().map(g -> new Gewaehlt(g.getDokument().getId(), g.getGleicheRang(),
                            g.getGleicheAnzahl(), g.getMerkmale().alsPosition(null))).toList());
            return jeZeugnis.get(dokumentId).zu(zeile.getMerkmale().alsPosition(zeile.getId()), vonHand);
        }

        Gewaehlt merke(Long dokumentId, LieferbelegPosition position) {
            return jeZeugnis.get(dokumentId).merke(position);
        }

        List<LieferbelegPosition> passendeZuerst(Long dokumentId, ZeugnisZeile zeile) {
            return jeZeugnis.get(dokumentId).allePassendeZuerst(zeile.getMerkmale().alsPosition(zeile.getId()));
        }

        /** Der Beleg, auf dem diese Zeilen stehen; ist das nicht klar, der erste der erlaubten. */
        Long beleg(Long dokumentId, List<ZeugnisZeile> zeilen, LieferantDokumentTyp typ, Collection<Long> erlaubt) {
            Optional<Long> genannt = zeilen.stream().flatMap(z -> zu(dokumentId, z).positionen().stream())
                    .filter(p -> p.typ() == typ).map(LieferbelegPosition::dokumentId).filter(erlaubt::contains)
                    .findFirst();
            return genannt.orElseGet(() -> erlaubt.stream().filter(Objects::nonNull).findFirst().orElse(null));
        }
    }
}
