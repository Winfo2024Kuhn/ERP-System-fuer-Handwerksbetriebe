package org.example.kalkulationsprogramm.service.gutschrift;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Bestellung.GutschriftVorschlag.Art;
import org.example.kalkulationsprogramm.service.Betragsansicht;
import org.example.kalkulationsprogramm.service.PositionsAufteilung;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Teil;
import org.example.kalkulationsprogramm.service.PositionsAufteilung.Ziel;
import org.example.kalkulationsprogramm.service.PositionsVergleich;
import org.example.kalkulationsprogramm.service.PositionsVergleich.Merkmal;
import org.example.kalkulationsprogramm.util.Pruefwert;

/**
 * Wohin der Betrag einer Gutschrift geht, abgeleitet aus der Zuordnung ihrer Rechnung. Reine Funktionen.
 *
 * <ol>
 *   <li>Die Rechnung hat nur ein Ziel → alles dorthin.</li>
 *   <li>Mehrere Ziele, auf der Gutschrift nur Rabatt oder Nebenkosten → im Verhältnis der Rechnungsanteile.</li>
 *   <li>Mehrere Ziele, und jede Ware-Zeile passt zu Rechnungspositionen mit genau einem Ziel → an diese Ziele.</li>
 *   <li>Sonst unklar: kein Betrag, nur ein Hinweis. Geraten wird nichts.</li>
 * </ol>
 * Projekte rechnen brutto, Kostenstellen netto, der Rundungsrest geht ans größte Ziel.
 */
public final class GutschriftAufteilung {

    private static final MathContext GENAU = MathContext.DECIMAL64;
    private static final int HUNDERT = 100;

    private GutschriftAufteilung() {
    }

    /** Ein Beleg mit allem, was die Regel braucht. */
    public record Beleg(LieferantDokument dokument, List<LieferantDokumentProjektAnteil> anteile,
            List<LieferantDokumentPosition> positionen) {

        LieferantGeschaeftsdokument daten() {
            return dokument.getGeschaeftsdaten();
        }
    }

    /**
     * @param betrag  positiv
     * @param prozent gesetzt, wenn die Rechnung nach Prozent geteilt ist. Die Nachkalkulation rechnet solche Anteile
     *                netto und feste Beträge brutto, also muss die Gutschrift genauso gespeichert werden
     * @param vorlage Anteil der Rechnung am selben Ziel: Namen, Beschreibung und Streckung kommen von dort
     */
    public record Zielbetrag(Ziel ziel, BigDecimal betrag, Integer prozent, LieferantDokumentProjektAnteil vorlage) {
    }

    /**
     * @param ziele          leer = keine Aufteilung möglich, dann steht der Grund in {@code hinweis}
     * @param positionsZiele nur bei {@link Art#POSITION}: Ziel je Ware-Zeile der Gutschrift
     */
    public record Ergebnis(Art art, List<Zielbetrag> ziele, String hinweis, Map<Long, Ziel> positionsZiele) {

        static Ergebnis unklar(String hinweis) {
            return new Ergebnis(Art.UNKLAR, List.of(), hinweis, Map.of());
        }

        /** Prüfwert über alles, was gespeichert würde. */
        public String stand() {
            StringBuilder text = new StringBuilder(art.name());
            ziele.forEach(z -> text.append('|').append(z.ziel().projektId()).append(':')
                    .append(z.ziel().kostenstelleId()).append(':').append(z.betrag().toPlainString()).append(':')
                    .append(z.prozent()).append(':').append(z.vorlage().getStreckungJahre()).append(':').append(z.vorlage().getStreckungStartJahr()));
            return Pruefwert.von(text.toString());
        }
    }

    /** So viel vom Beleg gehört dem Ziel; über alle Ziele zusammen 1. */
    private record Gewicht(Ziel ziel, LieferantDokumentProjektAnteil vorlage, BigDecimal anteil) {
    }

    public static Ergebnis von(Beleg gutschrift, Beleg rechnung) {
        if (rechnung.anteile().isEmpty()) {
            return Ergebnis.unklar(ohneZuordnung(rechnung.daten()));
        }
        Betragsansicht ansicht = Betragsansicht.von(gutschrift.daten(), gutschrift.positionen());
        BigDecimal netto = ansicht.beleg(ersterWert(gutschrift.daten().getBetragNetto(),
                gutschrift.daten().getBetragBrutto()));
        BigDecimal brutto = ansicht.beleg(ersterWert(gutschrift.daten().getBetragBrutto(),
                gutschrift.daten().getBetragNetto()));
        if (netto == null || netto.signum() == 0 || brutto.signum() == 0) {
            return Ergebnis.unklar("Auf der Gutschrift fehlt der Betrag. Trag ihn zuerst ein.");
        }
        List<Gewicht> gewichte = gewichte(rechnung);
        if (gewichte.size() > 1 && gutschrift.positionen().isEmpty()) {
            return Ergebnis.unklar("Bitte prüfen: Die Rechnung gehört zu mehreren Projekten oder Kostenstellen, und "
                    + "auf der Gutschrift sind keine Artikel ausgelesen.");
        }
        if (gewichte.size() > 1 && gutschrift.positionen().stream().anyMatch(LieferantDokumentPosition::istWare)) {
            return nachPositionen(gutschrift, rechnung, gewichte);
        }
        return imVerhaeltnis(gewichte, netto, brutto);
    }

    private static String ohneZuordnung(LieferantGeschaeftsdokument rechnung) {
        String nummer = rechnung.getDokumentNummer();
        String name = nummer == null || nummer.isBlank() ? "die Rechnung" : "die Rechnung " + nummer.trim();
        return Boolean.TRUE.equals(rechnung.getLagerbestellung())
                ? "Bitte prüfen: Du hast " + name + " als Lagerbestellung markiert. Markiere die Gutschrift genauso, "
                        + "dann zählt sie bei keinem Projekt."
                : "Ordne zuerst " + name + " zu.";
    }

    /** Je Ziel ein Gewicht; Projekte stehen brutto in der Rechnung, Kostenstellen netto. */
    private static List<Gewicht> gewichte(Beleg rechnung) {
        Map<Ziel, LieferantDokumentProjektAnteil> vorlagen = new LinkedHashMap<>();
        Map<Ziel, BigDecimal> summen = new HashMap<>();
        for (LieferantDokumentProjektAnteil anteil : rechnung.anteile()) {
            Ziel ziel = Ziel.von(anteil);
            vorlagen.putIfAbsent(ziel, anteil);
            summen.merge(ziel, anteilAmBeleg(anteil, rechnung.daten()), BigDecimal::add);
        }
        BigDecimal gesamt = summen.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return vorlagen.entrySet().stream().map(e -> new Gewicht(e.getKey(), e.getValue(), gesamt.signum() == 0
                ? BigDecimal.ZERO : summen.get(e.getKey()).divide(gesamt, GENAU))).toList();
    }

    private static BigDecimal anteilAmBeleg(LieferantDokumentProjektAnteil anteil, LieferantGeschaeftsdokument rechnung) {
        if (anteil.getProzent() != null) {
            return BigDecimal.valueOf(anteil.getProzent()).movePointLeft(2);
        }
        BigDecimal basis = anteil.isKostenstellenZuordnung()
                ? ersterWert(rechnung.getBetragNetto(), rechnung.getBetragBrutto())
                : ersterWert(rechnung.getBetragBrutto(), rechnung.getBetragNetto());
        BigDecimal betrag = anteil.getBerechneterBetrag();
        if (betrag == null) {
            return BigDecimal.ZERO;
        }
        return basis == null || basis.signum() == 0 ? betrag.abs() : betrag.divide(basis, GENAU).abs();
    }

    private static Ergebnis imVerhaeltnis(List<Gewicht> gewichte, BigDecimal netto, BigDecimal brutto) {
        List<BigDecimal> anteile = gewichte.size() == 1 ? List.of(BigDecimal.ONE)
                : gewichte.stream().map(Gewicht::anteil).toList();
        List<BigDecimal> nettoBetraege = PositionsAufteilung.verteile(netto, anteile);
        List<BigDecimal> bruttoBetraege = PositionsAufteilung.verteile(brutto, anteile);
        List<Zielbetrag> ziele = new ArrayList<>();
        boolean nachProzent = nachProzent(gewichte);
        for (int i = 0; i < gewichte.size(); i++) {
            Gewicht g = gewichte.get(i);
            BigDecimal betrag = g.ziel().istKostenstelle() ? nettoBetraege.get(i) : bruttoBetraege.get(i);
            // Ein Ziel mit so kleinem Anteil, dass kein Cent übrig bleibt, bekommt nichts
            if (anteile.get(i).signum() > 0 && betrag.signum() > 0) {
                ziele.add(new Zielbetrag(g.ziel(), betrag, !nachProzent ? null
                        : gewichte.size() == 1 ? HUNDERT : g.vorlage().getProzent(), g.vorlage()));
            }
        }
        return ziele.isEmpty() ? Ergebnis.unklar("Bitte prüfen: Die Anteile der Rechnung haben keinen Betrag.")
                : new Ergebnis(Art.GESAMT, List.copyOf(ziele), null, Map.of());
    }

    /** Gespeichert werden nur ganze Prozent; geht das nicht auf, bleibt es bei festen Beträgen. */
    private static boolean nachProzent(List<Gewicht> gewichte) {
        return gewichte.stream().allMatch(g -> g.vorlage().getProzent() != null) && (gewichte.size() == 1
                || gewichte.stream().mapToInt(g -> g.vorlage().getProzent()).sum() == HUNDERT);
    }

    private static Ergebnis nachPositionen(Beleg gutschrift, Beleg rechnung, List<Gewicht> gewichte) {
        Map<Ziel, LieferantDokumentProjektAnteil> vorlagen = new HashMap<>();
        gewichte.forEach(g -> vorlagen.put(g.ziel(), g.vorlage()));
        Map<Long, Ziel> ziele = new HashMap<>();
        for (LieferantDokumentPosition zeile : gutschrift.positionen()) {
            if (zeile.istWare()) {
                Ziel ziel = zielDerZeile(zeile, rechnung.positionen());
                if (!vorlagen.containsKey(ziel)) {
                    return Ergebnis.unklar("Bitte prüfen: Die Rechnung gehört zu mehreren Projekten oder "
                            + "Kostenstellen, und nicht jeder Artikel der Gutschrift lässt sich einem davon zuordnen.");
                }
                ziele.put(zeile.getId(), ziel);
            }
        }
        var betraege = Betragsansicht.teileAuf(gutschrift.daten(), gutschrift.positionen(), alsTeile(ziele), Map.of()).ziele();
        if (betraege.stream().anyMatch(z -> z.betrag() == null || z.betrag().signum() <= 0)) {
            return Ergebnis.unklar("Bitte prüfen: Die Artikel der Gutschrift ergeben nicht für jedes Projekt einen "
                    + "Betrag.");
        }
        return new Ergebnis(Art.POSITION, betraege.stream()
                .map(z -> new Zielbetrag(z.ziel(), z.betrag(), null, vorlagen.get(z.ziel()))).toList(), null, ziele);
    }

    /** Eine Zeile der Gutschrift geht immer ganz an ein Ziel. */
    private static Map<Long, List<Teil>> alsTeile(Map<Long, Ziel> ziele) {
        Map<Long, List<Teil>> teile = new HashMap<>();
        ziele.forEach((id, ziel) -> teile.put(id, List.of(new Teil(ziel, null))));
        return teile;
    }

    /**
     * Das Ziel der am besten passenden Rechnungspositionen; {@code null}, wenn keine passt oder die Ziele abweichen.
     * Ebenso, wenn die Zeile auch zu einer Position ohne Ziel passt: Nach erneutem Auslesen der Rechnung kann das die
     * richtige sein, das Ziel der anderen wäre geraten.
     */
    private static Ziel zielDerZeile(LieferantDokumentPosition zeile, List<LieferantDokumentPosition> rechnung) {
        List<Merkmal> gesucht = merkmal(zeile);
        double beste = 0;
        boolean gleicheNummer = false;
        Set<Ziel> ziele = new HashSet<>();
        for (LieferantDokumentPosition p : rechnung) {
            var paar = p.istWare() ? PositionsVergleich.paare(gesucht, merkmal(p)).stream().findFirst().orElse(null) : null;
            if (paar != null && !p.istZugeordnet()) {
                return null;
            }
            if (paar == null || gleicheNummer && !paar.gleicheNummer()) {
                continue;
            }
            if (paar.gleicheNummer() && !gleicheNummer || paar.aehnlichkeit() > beste) {
                ziele.clear();
            }
            if (ziele.isEmpty() || paar.aehnlichkeit() >= beste) {
                ziele.addAll(ziele(p));
                beste = paar.aehnlichkeit();
                gleicheNummer = paar.gleicheNummer();
            }
        }
        return ziele.size() == 1 ? ziele.iterator().next() : null;
    }

    private static List<Merkmal> merkmal(LieferantDokumentPosition p) {
        return PositionsVergleich.merkmal(p.getExterneArtikelnummer(), p.getBezeichnung(), p.getMenge()).stream().toList();
    }

    /** Alle Ziele der Rechnungsposition, nach Menge geteilt sind es mehrere. */
    private static List<Ziel> ziele(LieferantDokumentPosition p) {
        return p.zielanteile().stream().map(z -> new Ziel(z.projektId(), z.kostenstelleId())).toList();
    }

    private static BigDecimal ersterWert(BigDecimal a, BigDecimal b) {
        return a != null ? a : b;
    }
}
