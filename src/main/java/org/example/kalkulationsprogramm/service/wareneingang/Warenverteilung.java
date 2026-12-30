package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.wareneingang.ArtikelZuordnung.Treffer;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Lieferung;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Zeile;

/**
 * Verteilt die angekommene Ware auf Rechnungen, die älteste zuerst: Jedes Stück zählt genau einmal, und was eine ältere
 * Rechnung aus ihrem eigenen Lieferschein bekommt, geht der neueren nicht ab. Reine Rechnung ohne Datenbank.
 */
final class Warenverteilung {

    private final ArtikelZuordnung zuordnung;
    private final Map<String, Bestand> bestand = new HashMap<>();

    /** @param lieferungen eine je Nummer */
    Warenverteilung(ArtikelZuordnung zuordnung, Map<String, Lieferung> lieferungen) {
        this.zuordnung = zuordnung;
        lieferungen.forEach((nummer, lieferung) -> bestand.put(nummer, bestand(lieferung)));
    }

    /** Eine ältere Rechnung nimmt sich ihre Ware. Was das Programm nicht sicher weiß, lässt es liegen. */
    void bediene(List<GespeichertePosition> rechnung, List<String> lieferungen) {
        List<Treffer> treffer = zuordnung.ordneZu(rechnung);
        for (int i = 0; i < rechnung.size(); i++) {
            Bestellposition artikel = treffer.get(i).artikel();
            BigDecimal menge = artikel == null || !treffer.get(i).sicher() ? null
                    : Artikelmengen.verrechenbar(rechnung.get(i), artikel).orElse(null);
            if (menge != null && !istUnklar(artikel, lieferungen)) {
                nimm(artikel, menge, lieferungen);
            }
        }
    }

    /** @return 0, wenn nichts fehlt oder das Programm es nicht sicher weiß */
    BigDecimal fehlt(Bestellposition berechnet, List<String> lieferungen) {
        if (berechnet.bestellt() == null || istUnklar(berechnet, lieferungen)) {
            return BigDecimal.ZERO;
        }
        return nimm(berechnet, berechnet.bestellt(), lieferungen);
    }

    /** Dorthin führt der Link: lieber eine Lieferung, die mitzählt, und lieber eine kontrollierte. */
    Optional<Lieferung> fundort(Bestellposition artikel, Collection<String> zaehlen, Collection<String> weitere) {
        Set<String> alle = new HashSet<>(zaehlen);
        alle.addAll(weitere);
        return alle.stream().filter(n -> bestand.get(n).menge.containsKey(artikel))
                .min(Comparator.comparing((String n) -> !zaehlen.contains(n))
                        .thenComparing(n -> !bestand.get(n).lieferung.kontrolliert())
                        .thenComparing(n -> bestand.get(n).lieferung.id()))
                .map(n -> bestand.get(n).lieferung);
    }

    /** @return was danach noch fehlt */
    private BigDecimal nimm(Bestellposition artikel, BigDecimal menge, List<String> lieferungen) {
        BigDecimal rest = menge;
        for (String nummer : lieferungen) {
            BigDecimal da = bestand.get(nummer).menge.get(artikel);
            if (da != null) {
                BigDecimal genommen = da.min(rest);
                bestand.get(nummer).menge.put(artikel, da.subtract(genommen));
                rest = rest.subtract(genommen);
            }
        }
        return rest;
    }

    private boolean istUnklar(Bestellposition artikel, List<String> lieferungen) {
        return lieferungen.stream().anyMatch(n -> bestand.get(n).unklar.contains(artikel));
    }

    private Bestand bestand(Lieferung lieferung) {
        Bestand neu = new Bestand(lieferung, new HashMap<>(), new HashSet<>());
        List<Zeile> zeilen = lieferung.zeilen();
        List<Treffer> treffer = zuordnung.ordneZu(zeilen.stream().map(Zeile::ware).toList());
        for (int i = 0; i < zeilen.size(); i++) {
            Bestellposition artikel = treffer.get(i).artikel();
            if (artikel == null) {
                continue;
            }
            BigDecimal menge = Artikelmengen.verrechenbar(zeilen.get(i).ware(), artikel).orElse(null);
            boolean geklaert = zeilen.get(i).mangel() != null && !zeilen.get(i).mangelOffen();
            if (!treffer.get(i).sicher() || geklaert || menge == null) {
                neu.unklar.add(artikel);
            } else {
                neu.menge.merge(artikel, menge, BigDecimal::add);
            }
        }
        return neu;
    }

    /**
     * @param menge  noch nicht verteilt, nur sicher zugeordnete Ware
     * @param unklar unsicher, andere Einheit, nicht lesbar oder Mangel schon geklärt: Dafür gibt es keinen Hinweis
     */
    private record Bestand(Lieferung lieferung, Map<Bestellposition, BigDecimal> menge, Set<Bestellposition> unklar) {
    }
}
