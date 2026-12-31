package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Welche Lieferscheine und Rechnungen gehören zu einem Werkstoffzeugnis? Beide Richtungen nutzen dieselbe Regel, damit
 * das Projekt genau die Zeugnisse zeigt, bei denen das Zeugnis auch die Rechnung nennt. Grundlage ist das
 * {@link Belegnetz} des Wareneingangs; die Zahl der Abfragen hängt nicht von der Zahl der Belege ab.
 */
@Component
@RequiredArgsConstructor
public class BelegeZuZeugnissen {

    private final BelegnetzLader lader;

    /** Jeweils älteste zuerst; von einem doppelt abgelegten Lieferschein nur ein Exemplar. */
    public record Belege(List<Long> lieferscheine, List<Long> rechnungen) {
    }

    /** Je Zeugnis seine Belege. */
    public Map<Long, Belege> zu(Collection<Long> zeugnisIds) {
        if (zeugnisIds.isEmpty()) {
            return Map.of();
        }
        Belegnetz netz = lader.zuZeugnissen(zeugnisIds);
        Map<Long, Belege> ergebnis = new LinkedHashMap<>();
        zeugnisIds.forEach(id -> ergebnis.put(id, belege(netz, id)));
        return ergebnis;
    }

    /** Alle Zeugnisse, zu deren Belegen eine dieser Rechnungen gehört, ohne ausgeblendete. */
    public Map<Long, Belege> anRechnungen(Collection<Long> rechnungIds) {
        if (rechnungIds.isEmpty()) {
            return Map.of();
        }
        Belegnetz netz = lader.zeugnisseZuRechnungen(rechnungIds);
        Set<Long> gesucht = new HashSet<>(rechnungIds);
        Map<Long, Belege> ergebnis = new LinkedHashMap<>();
        netz.alle(LieferantDokumentTyp.WERKSTOFFZEUGNIS).stream().sorted().forEach(id -> {
            Belege belege = belege(netz, id);
            if (belege.rechnungen().stream().anyMatch(gesucht::contains)) {
                ergebnis.put(id, belege);
            }
        });
        return ergebnis;
    }

    private static Belege belege(Belegnetz netz, Long zeugnis) {
        List<Long> bestellungen = netz.verknuepfte(zeugnis, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        List<Long> lieferscheine = netz.verknuepfte(zeugnis, LieferantDokumentTyp.LIEFERSCHEIN);
        if (lieferscheine.isEmpty()) {
            // Das Zeugnis hängt nur an der Bestellung und gilt damit für alle ihre Lieferungen.
            lieferscheine = bestellungen.stream()
                    .flatMap(ab -> netz.verknuepfte(ab, LieferantDokumentTyp.LIEFERSCHEIN).stream()).distinct()
                    .sorted().toList();
        }
        Set<Long> rechnungen = new LinkedHashSet<>(netz.verknuepfte(zeugnis, LieferantDokumentTyp.RECHNUNG));
        lieferscheine.forEach(l -> rechnungen.addAll(netz.rechnungenZu(l)));
        if (lieferscheine.isEmpty()) {
            bestellungen.forEach(ab -> rechnungen.addAll(netz.verknuepfte(ab, LieferantDokumentTyp.RECHNUNG)));
        }
        return new Belege(netz.ohneDoppel(lieferscheine), rechnungen.stream().sorted().toList());
    }
}
