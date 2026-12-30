package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.example.kalkulationsprogramm.service.wareneingang.ArtikelZuordnung.Treffer;

/**
 * Stellt Bestellung, Lieferschein und schon Geliefertes nebeneinander (Regeln: docs/WARENEINGANG.md). Reine Rechnung
 * ohne Datenbank.
 */
final class LieferungsVergleich {

    private LieferungsVergleich() {
    }

    /**
     * @param bestellt  Warenzeilen der Auftragsbestätigung; leer = nur der Lieferschein zählt
     * @param geliefert Warenzeilen dieses Lieferscheins
     * @param andere    Warenzeilen je anderem Lieferschein zur selben Bestellung
     * @return Abweichungen zuerst, sonst in Belegreihenfolge; leer, wenn der Lieferschein keine lesbaren Zeilen hat
     */
    static List<Position> vergleiche(List<GespeichertePosition> bestellt, List<GespeichertePosition> geliefert,
                                     List<List<GespeichertePosition>> andere) {
        List<Position> ergebnis = new ArrayList<>();
        if (geliefert.isEmpty()) {
            return ergebnis;
        }
        if (bestellt.isEmpty()) {
            geliefert.forEach(z -> ergebnis.add(ausLieferschein(z, null,
                    menge(z) == null ? WareneingangHinweis.UNSICHER : null)));
            return sortiert(ergebnis);
        }
        List<Bestellposition> artikel = Bestellposition.aus(bestellt);
        ArtikelZuordnung zuordnung = new ArtikelZuordnung(artikel);
        for (List<GespeichertePosition> lieferschein : andere) {
            List<Treffer> treffer = zuordnung.ordneZu(lieferschein);
            for (int i = 0; i < lieferschein.size(); i++) {
                if (treffer.get(i).artikel() != null && treffer.get(i).sicher()) {
                    treffer.get(i).artikel().liefereFrueher(lieferschein.get(i));
                }
            }
        }
        List<Treffer> treffer = zuordnung.ordneZu(geliefert);
        for (int i = 0; i < geliefert.size(); i++) {
            if (treffer.get(i).artikel() != null && treffer.get(i).sicher()) {
                treffer.get(i).artikel().liefereHier(geliefert.get(i));
            }
        }
        Set<Bestellposition> gezeigt = new HashSet<>();
        for (int i = 0; i < geliefert.size(); i++) {
            ergebnis.add(position(geliefert.get(i), treffer.get(i), gezeigt));
        }
        artikel.stream().filter(a -> !gezeigt.contains(a) && !a.schonVollstaendig())
                .forEach(a -> ergebnis.add(fehlt(a)));
        return sortiert(ergebnis);
    }

    private static Position position(GespeichertePosition zeile, Treffer treffer, Set<Bestellposition> gezeigt) {
        Bestellposition artikel = treffer.artikel();
        if (artikel == null) {
            return ausLieferschein(zeile, null, treffer.sicher() && menge(zeile) != null
                    ? WareneingangHinweis.NICHT_BESTELLT : WareneingangHinweis.UNSICHER);
        }
        if (!treffer.sicher()) {
            // Gehört eine andere Zeile sicher zu dem Artikel, steht die Bestellmenge schon dort.
            boolean zeigen = !artikel.hierGeliefert() && gezeigt.add(artikel);
            return ausLieferschein(zeile, zeigen ? artikel : null, WareneingangHinweis.UNSICHER);
        }
        gezeigt.add(artikel);
        return ausLieferschein(zeile, artikel, hinweis(zeile, artikel));
    }

    private static WareneingangHinweis hinweis(GespeichertePosition zeile, Bestellposition artikel) {
        if (menge(zeile) == null) {
            return WareneingangHinweis.UNSICHER;
        }
        if (artikel.andereEinheit()) {
            return WareneingangHinweis.EINHEIT_PRUEFEN;
        }
        if (artikel.unklar()) {
            return WareneingangHinweis.UNSICHER;
        }
        int vergleich = artikel.vergleicheMitBestellung();
        if (vergleich == 0) {
            return null;
        }
        return vergleich > 0 ? WareneingangHinweis.MEHR_ALS_BESTELLT : WareneingangHinweis.NOCH_OFFEN;
    }

    private static Position ausLieferschein(GespeichertePosition z, Bestellposition artikel,
                                            WareneingangHinweis hinweis) {
        return new Position("L" + z.id(), z.bezeichnung(), z.externeArtikelnummer(), z.werkstoff(), z.abmessung(),
                z.charge(), z.mengeneinheit(), artikel == null ? null : artikel.bestellt(),
                artikel == null ? null : artikel.zeile().mengeneinheit(), menge(z),
                artikel == null ? null : artikel.schonGeliefert(), hinweis);
    }

    private static Position fehlt(Bestellposition artikel) {
        GespeichertePosition z = artikel.zeile();
        return new Position("B" + z.id(), z.bezeichnung(), z.externeArtikelnummer(), z.werkstoff(), z.abmessung(), null,
                z.mengeneinheit(), artikel.bestellt(), z.mengeneinheit(), null, artikel.schonGeliefert(),
                WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN);
    }

    private static BigDecimal menge(GespeichertePosition zeile) {
        return Bestellposition.lesbar(zeile.menge()).orElse(null);
    }

    private static List<Position> sortiert(List<Position> positionen) {
        return positionen.stream().sorted(Comparator.comparingInt((Position p) -> rang(p.hinweis()))).toList();
    }

    private static int rang(WareneingangHinweis hinweis) {
        if (hinweis == null || !hinweis.istAbweichung()) {
            return 2;
        }
        return hinweis == WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN ? 1 : 0;
    }
}
