package org.example.kalkulationsprogramm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Teil;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Ziel;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.ZielBetrag;

/**
 * Passen die gespeicherten Beträge je Projekt und Kostenstelle noch zu den Zielen der Positionen? Gerechnet wird wie
 * beim Speichern der Aufteilung ({@link Betragsansicht#teileAuf}), verglichen auf den Cent. Rein.
 *
 * <p>Beim Speichern trägt das größte Ziel den Rundungsrest. Sind mehrere gleich groß, entschied die damalige
 * Reihenfolge der Positionen und Teilmengen, und die lässt sich später nicht sicher herleiten. Deshalb darf der Rest
 * bei jedem der größten Ziele liegen, aber nur bei einem und nur in genau der Höhe, mit der die Summe aufgeht. Alles
 * andere ist eine echte Abweichung.
 */
final class AufteilungsBetraege {

    /** Weit unter jedem echten Unterschied, weit über dem Rechenrauschen anders gereihter Summen. */
    private static final BigDecimal GLEICHER_ANTEIL = new BigDecimal("1E-12");
    private static final BigDecimal RAUSCHEN = new BigDecimal("1E-7");

    private AufteilungsBetraege() {
    }

    /** Ein Ziel: gespeicherter Betrag und der genaue Betrag vor dem Runden, beide in der {@link Betragsansicht}. */
    private record Vergleich(boolean kostenstelle, BigDecimal anteil, BigDecimal gespeichert, BigDecimal genau,
            BigDecimal genauNetto, BigDecimal genauBrutto) {

        boolean istGerundet() {
            return gespeichert.compareTo(kleinste(genau)) == 0 || gespeichert.compareTo(groesste(genau)) == 0;
        }
    }

    static boolean passenZu(LieferantGeschaeftsdokument gd, List<LieferantDokumentPosition> positionen,
            List<LieferantDokumentProjektAnteil> gespeichert) {
        Betragsansicht ansicht = Betragsansicht.von(gd, positionen);
        Map<Ziel, BigDecimal> gebucht = new HashMap<>();
        for (LieferantDokumentProjektAnteil anteil : gespeichert) {
            BigDecimal betrag = anteil.getBerechneterBetrag() != null ? anteil.getWirksamerBetrag()
                    : ansicht.gespeichert(anteil.getAbsoluterBetrag());
            if (betrag == null || betrag.compareTo(ansicht.gespeichert(betrag)) != 0) {
                return false;
            }
            gebucht.merge(Ziel.von(anteil), betrag, BigDecimal::add);
        }
        List<ZielBetrag> gerechnet = Betragsansicht.teileAuf(gd, positionen, teile(positionen), Map.of()).ziele();
        if (gerechnet.size() != gebucht.size() || gerechnet.stream()
                .anyMatch(z -> z.belegAnteil() == null || !gebucht.containsKey(z.ziel()))) {
            return false;
        }
        return gerechnet.isEmpty() || restLiegtRichtig(gerechnet, gebucht, ansicht);
    }

    private static boolean restLiegtRichtig(List<ZielBetrag> gerechnet, Map<Ziel, BigDecimal> gebucht,
            Betragsansicht ansicht) {
        BigDecimal netto = gerechnet.stream().map(ZielBetrag::betragNetto).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal brutto = gerechnet.stream().map(ZielBetrag::betragBrutto).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Vergleich> ziele = gerechnet.stream()
                .map(z -> vergleich(z, gebucht.get(z.ziel()), netto, brutto, ansicht)).toList();
        BigDecimal groessterAnteil = ziele.stream().map(z -> z.anteil().abs()).reduce(BigDecimal.ZERO, BigDecimal::max);
        return ziele.stream()
                .filter(z -> groessterAnteil.subtract(z.anteil().abs()).compareTo(GLEICHER_ANTEIL) <= 0)
                .anyMatch(z -> traegtDenRest(z, ziele, z.kostenstelle() ? netto : brutto));
    }

    private static Vergleich vergleich(ZielBetrag z, BigDecimal gebucht, BigDecimal netto, BigDecimal brutto,
            Betragsansicht ansicht) {
        BigDecimal genauNetto = netto.multiply(z.belegAnteil());
        BigDecimal genauBrutto = brutto.multiply(z.belegAnteil());
        BigDecimal genau = z.ziel().istKostenstelle() ? genauNetto : genauBrutto;
        // Bei Gutschriften ist jeder Anteil mit Minus gespeichert, auch der einer Gegenbuchung.
        BigDecimal wert = !ansicht.gutschrift() ? gebucht : genau.signum() < 0 ? gebucht : gebucht.negate();
        return new Vergleich(z.ziel().istKostenstelle(), z.belegAnteil(), wert, genau, genauNetto, genauBrutto);
    }

    /** Alle anderen sind nur gerundet, und mit diesem Ziel geht die Summe genau auf. */
    private static boolean traegtDenRest(Vergleich traeger, List<Vergleich> ziele, BigDecimal gesamt) {
        BigDecimal mindestens = traeger.gespeichert();
        BigDecimal hoechstens = traeger.gespeichert();
        for (Vergleich z : ziele) {
            if (z == traeger) {
                continue;
            }
            if (!z.istGerundet()) {
                return false;
            }
            // Ein Projekt steht brutto, eine Kostenstelle netto: Der andere Betrag ist nicht gespeichert.
            boolean gleicheArt = z.kostenstelle() == traeger.kostenstelle();
            BigDecimal genau = traeger.kostenstelle() ? z.genauNetto() : z.genauBrutto();
            mindestens = mindestens.add(gleicheArt ? z.gespeichert() : kleinste(genau));
            hoechstens = hoechstens.add(gleicheArt ? z.gespeichert() : groesste(genau));
        }
        return mindestens.compareTo(gesamt) <= 0 && gesamt.compareTo(hoechstens) <= 0;
    }

    /** Liegt der Betrag auf einem halben Cent, entscheidet das Rechenrauschen, wohin gerundet wird. */
    private static BigDecimal kleinste(BigDecimal genau) {
        return genau.subtract(RAUSCHEN).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal groesste(BigDecimal genau) {
        return genau.add(RAUSCHEN).setScale(2, RoundingMode.HALF_UP);
    }

    private static Map<Long, List<Teil>> teile(List<LieferantDokumentPosition> positionen) {
        Map<Long, List<Teil>> teile = new HashMap<>();
        positionen.stream().filter(LieferantDokumentPosition::istWare).forEach(p -> teile.put(p.getId(),
                p.zielanteile().stream().map(z -> new Teil(new Ziel(z.projektId(), z.kostenstelleId()), z.menge()))
                        .toList()));
        return teile;
    }
}
