package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.ZeugnisEntscheidung;
import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.dto.LieferbelegPosition;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.wareneingang.RechnungsTreffer;
import org.example.kalkulationsprogramm.service.zeugnis.MerkmalsVergleich.Grad;
import org.example.kalkulationsprogramm.service.zeugnis.MerkmalsVergleich.Vergleichbar;

/**
 * Zu welchen Positionen gehört eine Zeugniszeile? Erst auf dem Lieferschein, von dort auf die Rechnung; ohne lesbaren
 * Lieferschein direkt auf die Rechnung (docs/WERKSTOFFZEUGNISSE.md). Eine Entscheidung von Hand geht immer vor. Reine
 * Rechnung über die aktuellen Belege, gespeichert wird davon nichts.
 */
final class ZeugnisZuordnung {

    enum Stand {
        ZUGEORDNET, VORSCHLAG, OFFEN,
        /** Von Hand gelöst. */
        KEINE
    }

    enum Herkunft {
        AUTOMATISCH, HAND
    }

    /**
     * Eine von Hand gewählte Position, wie sie damals auf dem Beleg stand.
     *
     * @param rang   die wievielte von gleichen Zeilen des Belegs, ab 1
     * @param anzahl so viele gleiche Zeilen hatte der Beleg
     */
    record Gewaehlt(Long dokumentId, int rang, int anzahl, GespeichertePosition kopie) {
    }

    record Entscheidung(ZeugnisEntscheidung art, List<Gewaehlt> gewaehlt) {
    }

    /**
     * @param herkunft                     {@code null}, wenn nichts passt
     * @param positionen                   gelten sicher, auch wenn daneben noch ein Vorschlag offen ist
     * @param vorschlaege                  nur bei {@link Stand#VORSCHLAG}: was noch offen ist, beste zuerst
     * @param moeglicheRechnungspositionen nur bei {@link Stand#VORSCHLAG}: darüber ist er bei einem Projekt offen
     */
    record Ergebnis(Stand stand, Herkunft herkunft, List<LieferbelegPosition> positionen, List<LieferbelegPosition> vorschlaege,
                    List<LieferbelegPosition> moeglicheRechnungspositionen) {

        private static Ergebnis offen() {
            return new Ergebnis(Stand.OFFEN, null, List.of(), List.of(), List.of());
        }

        private static Ergebnis zugeordnet(Herkunft herkunft, Collection<LieferbelegPosition> positionen) {
            return new Ergebnis(Stand.ZUGEORDNET, herkunft, List.copyOf(positionen), List.of(), List.of());
        }
    }

    private final Map<Long, Vergleichbar> zerlegt = new HashMap<>();
    private final List<LieferbelegPosition> lieferschein;
    private final boolean lieferscheinUnvollstaendig;
    private final List<LieferbelegPosition> rechnung;
    /** Sichere Rechnungsposition je Lieferscheinposition. */
    private final Map<Long, LieferbelegPosition> aufRechnung = new HashMap<>();

    /**
     * @param lieferscheinUnvollstaendig es gibt keinen Lieferschein, oder auf einem ist keine Position ausgelesen
     */
    ZeugnisZuordnung(List<LieferbelegPosition> lieferschein, boolean lieferscheinUnvollstaendig,
                     List<LieferbelegPosition> rechnung) {
        this.lieferschein = lieferschein;
        this.lieferscheinUnvollstaendig = lieferscheinUnvollstaendig;
        this.rechnung = rechnung;
        Stream.concat(lieferschein.stream(), rechnung.stream())
                .forEach(p -> zerlegt.put(p.id(), Vergleichbar.von(p.ware())));
        verbindeMitRechnung();
    }

    private void verbindeMitRechnung() {
        Map<Long, LieferbelegPosition> nachId = new HashMap<>();
        rechnung.forEach(p -> nachId.put(p.id(), p));
        List<Optional<GespeichertePosition>> treffer = RechnungsTreffer.sichere(
                lieferschein.stream().map(LieferbelegPosition::ware).toList(),
                rechnung.stream().map(LieferbelegPosition::ware).toList());
        for (int i = 0; i < treffer.size(); i++) {
            LieferbelegPosition geliefert = lieferschein.get(i);
            treffer.get(i).map(t -> nachId.get(t.id()))
                    .filter(p -> grad(zerlegt.get(geliefert.id()), p) != Grad.WIDERSPRUCH)
                    .ifPresent(p -> aufRechnung.put(geliefert.id(), p));
        }
    }

    /** Alle Positionen der Belege, die passenden zuerst. */
    List<LieferbelegPosition> allePassendeZuerst(GespeichertePosition zeile) {
        Vergleichbar gesucht = Vergleichbar.von(zeile);
        return Stream.concat(lieferschein.stream(), rechnung.stream())
                .sorted(Comparator.comparing((LieferbelegPosition p) -> rang(gesucht, p)).reversed()).toList();
    }

    Ergebnis zu(GespeichertePosition zeile, Entscheidung entscheidung) {
        if (entscheidung == null || entscheidung.art() == null) {
            return automatisch(zeile);
        }
        if (entscheidung.art() == ZeugnisEntscheidung.KEINE) {
            return new Ergebnis(Stand.KEINE, Herkunft.HAND, List.of(), List.of(), List.of());
        }
        // Alle gewählten Belege sind gelöscht: Es gibt nichts mehr, woran die Entscheidung hängt.
        return entscheidung.gewaehlt().isEmpty() ? automatisch(zeile) : vonHand(zeile, entscheidung.gewaehlt());
    }

    private Ergebnis automatisch(GespeichertePosition zeile) {
        Vergleichbar gesucht = Vergleichbar.von(zeile);
        Kandidaten amLieferschein = kandidaten(gesucht, lieferschein, true);
        if (!amLieferschein.positionen().isEmpty()) {
            return amLieferschein.sicher() ? weiterZurRechnung(gesucht, amLieferschein.positionen(),
                    Herkunft.AUTOMATISCH) : vorschlag(gesucht, Herkunft.AUTOMATISCH, List.of(), amLieferschein.positionen());
        }
        if (!lieferscheinUnvollstaendig) {
            return Ergebnis.offen();
        }
        Kandidaten direkt = kandidaten(gesucht, rechnung, false);
        if (direkt.positionen().isEmpty()) {
            return Ergebnis.offen();
        }
        return direkt.sicher() ? Ergebnis.zugeordnet(Herkunft.AUTOMATISCH, direkt.positionen())
                : vorschlag(gesucht, Herkunft.AUTOMATISCH, List.of(), direkt.positionen());
    }

    /** Hängt an die Lieferscheinpositionen ihre Rechnungspositionen. */
    private Ergebnis weiterZurRechnung(Vergleichbar gesucht, List<LieferbelegPosition> geliefert, Herkunft herkunft) {
        Set<LieferbelegPosition> berechnet = new LinkedHashSet<>();
        Set<LieferbelegPosition> unsicher = new LinkedHashSet<>();
        for (LieferbelegPosition p : geliefert) {
            LieferbelegPosition sicher = aufRechnung.get(p.id());
            if (sicher != null) {
                berechnet.add(sicher);
            } else {
                unsicher.addAll(moeglicheRechnung(p));
            }
        }
        if (berechnet.isEmpty() && !unsicher.isEmpty()) {
            Kandidaten direkt = kandidaten(gesucht, rechnung, false);
            if (direkt.sicher()) {
                berechnet.addAll(direkt.positionen());
                unsicher.clear();
            }
        }
        unsicher.removeAll(berechnet);
        List<LieferbelegPosition> sicher = Stream.concat(geliefert.stream(), berechnet.stream()).toList();
        return unsicher.isEmpty() ? Ergebnis.zugeordnet(herkunft, sicher)
                : vorschlag(gesucht, herkunft, sicher, List.copyOf(unsicher));
    }

    private List<LieferbelegPosition> moeglicheRechnung(LieferbelegPosition geliefert) {
        return kandidaten(zerlegt.get(geliefert.id()), rechnung, false).positionen();
    }

    private Ergebnis vorschlag(Vergleichbar gesucht, Herkunft herkunft, List<LieferbelegPosition> sicher,
                               List<LieferbelegPosition> vorschlaege) {
        Set<LieferbelegPosition> moeglich = new LinkedHashSet<>();
        for (LieferbelegPosition p : vorschlaege) {
            if (p.istRechnung()) {
                moeglich.add(p);
            } else if (aufRechnung.containsKey(p.id())) {
                moeglich.add(aufRechnung.get(p.id()));
            } else {
                moeglich.addAll(moeglicheRechnung(p));
            }
        }
        List<LieferbelegPosition> sortiert = vorschlaege.stream()
                .sorted(Comparator.comparing((LieferbelegPosition p) -> rang(gesucht, p)).reversed()).toList();
        return new Ergebnis(Stand.VORSCHLAG, herkunft, sicher, sortiert, List.copyOf(moeglich));
    }

    // ------------------------------------------------------------ Kandidaten

    /** @param sicher diese Positionen und keine anderen */
    private record Kandidaten(List<LieferbelegPosition> positionen, boolean sicher) {
    }

    /** @param chargeMehrfach dürfen mehrere Positionen mit derselben Charge alle automatisch gelten? */
    private Kandidaten kandidaten(Vergleichbar gesucht, List<LieferbelegPosition> positionen, boolean chargeMehrfach) {
        Map<Grad, List<LieferbelegPosition>> nachGrad = new HashMap<>();
        for (LieferbelegPosition p : positionen) {
            Grad grad = grad(gesucht, p);
            if (grad.reichtFuerVorschlag()) {
                nachGrad.computeIfAbsent(grad, g -> new ArrayList<>()).add(p);
            }
        }
        List<LieferbelegPosition> gleicheCharge = nachGrad.getOrDefault(Grad.CHARGE, List.of());
        if (!gleicheCharge.isEmpty()) {
            return new Kandidaten(gleicheCharge, chargeMehrfach || gleicheCharge.size() == 1);
        }
        List<LieferbelegPosition> stark = nachGrad.entrySet().stream().filter(e -> e.getKey().reichtFuerAutomatik())
                .flatMap(e -> e.getValue().stream()).toList();
        List<LieferbelegPosition> alle = nachGrad.values().stream().flatMap(List::stream).toList();
        // Eine Zeile, der nur Angaben fehlen, könnte ebenso gemeint sein. Gegen die Artikelnummer zählt sie nicht.
        boolean eindeutig = stark.size() == 1 && (alle.size() == 1 || nachGrad.containsKey(Grad.ARTIKELNUMMER));
        return eindeutig ? new Kandidaten(stark, true) : new Kandidaten(alle, false);
    }

    private Grad grad(Vergleichbar gesucht, LieferbelegPosition p) {
        return MerkmalsVergleich.vergleiche(gesucht, zerlegt.get(p.id())).grad();
    }

    private double rang(Vergleichbar gesucht, LieferbelegPosition p) {
        MerkmalsVergleich.Ergebnis e = MerkmalsVergleich.vergleiche(gesucht, zerlegt.get(p.id()));
        return e.grad().ordinal() * 10 + e.punkte();
    }

    // ------------------------------------------------------------ von Hand

    private Ergebnis vonHand(GespeichertePosition zeile, List<Gewaehlt> gewaehlt) {
        Set<LieferbelegPosition> gefunden = new LinkedHashSet<>();
        Set<LieferbelegPosition> offen = new LinkedHashSet<>();
        boolean alleGefunden = true;
        boolean ohneSpur = false;
        boolean rechnungGewaehlt = false;
        for (Gewaehlt g : gewaehlt) {
            List<LieferbelegPosition> imBeleg = imBeleg(g.dokumentId());
            Optional<LieferbelegPosition> treffer = wiederfinden(g, imBeleg);
            rechnungGewaehlt |= imBeleg.isEmpty() || imBeleg.getFirst().istRechnung();
            if (treffer.isPresent()) {
                gefunden.add(treffer.get());
                continue;
            }
            List<LieferbelegPosition> aehnlich = kandidaten(Vergleichbar.von(g.kopie()), imBeleg, false).positionen();
            offen.addAll(aehnlich);
            ohneSpur |= aehnlich.isEmpty();
            alleGefunden = false;
        }
        Vergleichbar gesucht = Vergleichbar.von(zeile);
        // Ist eine Rechnungsposition gewählt, gilt genau diese, auch wenn sie gerade nicht zu finden ist.
        List<LieferbelegPosition> geordnet = Stream.concat(lieferschein.stream(), rechnung.stream())
                .filter(gefunden::contains).toList();
        Ergebnis weiter = rechnungGewaehlt ? Ergebnis.zugeordnet(Herkunft.HAND, geordnet)
                : weiterZurRechnung(gesucht, geordnet, Herkunft.HAND);
        if (alleGefunden) {
            return weiter;
        }
        offen.addAll(weiter.vorschlaege());
        if (offen.isEmpty()) {
            Ergebnis automatisch = automatisch(zeile);
            offen.addAll(automatisch.positionen());
            offen.addAll(automatisch.vorschlaege());
        }
        weiter.positionen().forEach(offen::remove);
        Ergebnis e = vorschlag(gesucht, Herkunft.HAND, weiter.positionen(), List.copyOf(offen));
        // Woran die Entscheidung hing, weiß niemand mehr: Dann fragt jedes Projekt dieser Rechnungen nach.
        return ohneSpur || e.moeglicheRechnungspositionen().isEmpty()
                ? new Ergebnis(e.stand(), e.herkunft(), e.positionen(), e.vorschlaege(), rechnung) : e;
    }

    private List<LieferbelegPosition> imBeleg(Long dokumentId) {
        return Stream.concat(lieferschein.stream(), rechnung.stream()).filter(p -> p.dokumentId().equals(dokumentId))
                .toList();
    }

    /** Zeilen mit genau diesen Angaben, in Belegreihenfolge. */
    private static List<LieferbelegPosition> gleiche(GespeichertePosition kopie, List<LieferbelegPosition> imBeleg) {
        ZeugnisMerkmale gesucht = ZeugnisMerkmale.von(kopie).vereinheitlicht();
        return imBeleg.stream().filter(p -> ZeugnisMerkmale.von(p.ware()).vereinheitlicht().equals(gesucht))
                .sorted(Comparator.comparingInt(LieferbelegPosition::positionNr)).toList();
    }

    /** Hält eine Position so fest, dass sie sich nach erneutem Auslesen wiederfinden lässt. */
    Gewaehlt merke(LieferbelegPosition position) {
        List<LieferbelegPosition> gleich = gleiche(position.ware(), imBeleg(position.dokumentId()));
        return new Gewaehlt(position.dokumentId(), gleich.indexOf(position) + 1, gleich.size(), position.ware());
    }

    /**
     * Die gewählte Position in ihrem Beleg; leer, wenn es sie nicht mehr eindeutig gibt. Unter gleichen Zeilen zählt
     * der Rang, nicht die Nummer im Beleg: Die verschiebt sich, sobald davor eine andere Zeile dazukommt oder
     * wegfällt. Sind es mehr oder weniger gleiche als damals, weiß niemand, welche gemeint war.
     */
    private Optional<LieferbelegPosition> wiederfinden(Gewaehlt g, List<LieferbelegPosition> imBeleg) {
        List<LieferbelegPosition> gleich = gleiche(g.kopie(), imBeleg);
        if (!gleich.isEmpty() || g.anzahl() > 1) {
            return gleich.size() == g.anzahl() ? Optional.of(gleich.get(g.rang() - 1)) : Optional.empty();
        }
        Kandidaten andere = kandidaten(Vergleichbar.von(g.kopie()), imBeleg, false);
        return andere.sicher() ? Optional.of(andere.positionen().getFirst()) : Optional.empty();
    }
}
