package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Kostenstellen der Belege für das Steuerberater-Paket. Steht der Beleg als Lieferanten-Dokument in der Bestellkette,
 * hängen sie dort und nicht mehr am Beleg. Projekte gehen nicht mit, der Rest bleibt wie bisher ohne Kostenstelle.
 * Reine Regel, ohne Datenbank.
 */
final class KostenstellenFuerExport {

    private KostenstellenFuerExport() {
    }

    /** Aufteilung je Beleg-ID: die am Beleg, sonst die am Lieferanten-Dokument (nicht gespeicherte Kopien). */
    static Map<Long, List<BelegKostenstellenAnteil>> aufteilung(List<Beleg> belege,
            List<BelegKostenstellenAnteil> amBeleg, Map<Long, LieferantDokument> dokumente) {
        Map<Long, List<BelegKostenstellenAnteil>> ergebnis = new HashMap<>(amBeleg.stream()
                .filter(a -> a.getKostenstelle() != null)
                .collect(Collectors.groupingBy(a -> a.getBeleg().getId())));
        for (Beleg beleg : belege) {
            LieferantDokument dokument = dokumente.get(beleg.getId());
            if (dokument != null && beleg.getKostenstelle() == null && !ergebnis.containsKey(beleg.getId())) {
                List<BelegKostenstellenAnteil> anteile = ausDokument(beleg, dokument);
                if (!anteile.isEmpty()) {
                    ergebnis.put(beleg.getId(), anteile);
                }
            }
        }
        return ergebnis;
    }

    /** Namen für die Spalte „Kostenstelle“, bei mehreren mit Komma. */
    static String namen(Beleg beleg, List<BelegKostenstellenAnteil> aufteilung) {
        if (beleg.getKostenstelle() != null) {
            return beleg.getKostenstelle().getBezeichnung();
        }
        return aufteilung.stream().map(BelegKostenstellenAnteil::getKostenstelle).filter(Objects::nonNull)
                .map(k -> k.getBezeichnung()).distinct().collect(Collectors.joining(", "));
    }

    private static List<BelegKostenstellenAnteil> ausDokument(Beleg beleg, LieferantDokument dokument) {
        List<BelegKostenstellenAnteil> anteile = new ArrayList<>();
        // Eine genehmigte oder bezahlte Rechnung kann einen anderen Betrag haben als der später korrigierte Beleg.
        // Mehr als den Belegbetrag nimmt der Export nicht an, deshalb wird hier begrenzt.
        BigDecimal rest = beleg.getBuchungsbetragNetto() == null ? BigDecimal.ZERO
                : beleg.getBuchungsbetragNetto().abs();
        List<LieferantDokumentProjektAnteil> amDokument = dokument.getProjektAnteile().stream()
                .sorted(Comparator.comparing(LieferantDokumentProjektAnteil::getId,
                        Comparator.nullsLast(Comparator.naturalOrder()))).toList();
        for (LieferantDokumentProjektAnteil a : amDokument) {
            if (a.getKostenstelle() == null || a.getBerechneterBetrag() == null) {
                continue;
            }
            BigDecimal betrag = a.getBerechneterBetrag().abs().min(rest);
            if (betrag.signum() == 0) {
                continue;
            }
            rest = rest.subtract(betrag);
            BelegKostenstellenAnteil kopie = new BelegKostenstellenAnteil();
            kopie.setBeleg(beleg);
            kopie.setKostenstelle(a.getKostenstelle());
            kopie.setBerechneterBetrag(betrag);
            anteile.add(kopie);
        }
        return anteile;
    }
}
