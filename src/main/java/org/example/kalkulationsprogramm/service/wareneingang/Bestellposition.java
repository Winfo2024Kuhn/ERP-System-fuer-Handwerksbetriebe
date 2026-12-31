package org.example.kalkulationsprogramm.service.wareneingang;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.PositionsVergleich;
import org.example.kalkulationsprogramm.service.PositionsVergleich.Merkmal;

/**
 * Ein bestellter Artikel mit allem, was dazu geliefert wurde. Steht derselbe Artikel in mehreren Zeilen der
 * Auftragsbestätigung, ist es trotzdem eine Bestellposition.
 */
final class Bestellposition {

    private final GespeichertePosition zeile;
    private final Merkmal merkmal;
    private BigDecimal bestellt;
    private BigDecimal schonGeliefert;
    private BigDecimal aufDiesemLieferschein = BigDecimal.ZERO;
    private boolean hierGeliefert;
    private boolean andereEinheit;
    private boolean mengeUnklar;

    private Bestellposition(GespeichertePosition zeile) {
        this.zeile = zeile;
        this.merkmal = merkmal(zeile).orElse(null);
        this.bestellt = lesbar(zeile.menge()).filter(m -> m.signum() > 0).orElse(null);
    }

    static List<Bestellposition> aus(List<GespeichertePosition> zeilen) {
        List<Bestellposition> ergebnis = new ArrayList<>();
        for (GespeichertePosition zeile : zeilen) {
            Bestellposition neu = new Bestellposition(zeile);
            ergebnis.stream().filter(vorhanden -> vorhanden.istDerselbeArtikel(neu)).findFirst()
                    .ifPresentOrElse(vorhanden -> vorhanden.fasseZusammen(neu), () -> ergebnis.add(neu));
        }
        return ergebnis;
    }

    /** Ohne Zusammenfassen: Jede Zeile bleibt für sich. */
    static Bestellposition einzeln(GespeichertePosition zeile) {
        return new Bestellposition(zeile);
    }

    static boolean derselbeArtikel(GespeichertePosition a, GespeichertePosition b) {
        return new Bestellposition(a).istDerselbeArtikel(new Bestellposition(b));
    }

    static Optional<Merkmal> merkmal(GespeichertePosition zeile) {
        return PositionsVergleich.merkmal(zeile.externeArtikelnummer(), zeile.bezeichnung(), zeile.menge());
    }

    /** Fehlende und negative Mengen hat die KI falsch oder gar nicht gelesen. 0 heißt: „Rest folgt“. */
    static Optional<BigDecimal> lesbar(BigDecimal menge) {
        return Optional.ofNullable(menge).filter(m -> m.signum() >= 0);
    }

    private boolean istDerselbeArtikel(Bestellposition andere) {
        return merkmal != null && andere.merkmal != null
                && Objects.equals(merkmal.artikelnummer(), andere.merkmal.artikelnummer())
                && gleicheWoerter(andere.merkmal.woerter())
                && Mengeneinheit.gleich(zeile.mengeneinheit(), andere.zeile.mengeneinheit())
                && Objects.equals(zeile.abmessung(), andere.zeile.abmessung())
                && Objects.equals(zeile.werkstoff(), andere.zeile.werkstoff());
    }

    boolean gleicheWoerter(Set<String> woerter) {
        return merkmal.woerter().equals(woerter);
    }

    private void fasseZusammen(Bestellposition andere) {
        bestellt = bestellt == null || andere.bestellt == null ? null : bestellt.add(andere.bestellt);
    }

    void liefereFrueher(GespeichertePosition geliefert) {
        BigDecimal menge = verrechenbar(geliefert);
        if (menge != null) {
            schonGeliefert = schonGeliefert == null ? menge : schonGeliefert.add(menge);
        }
    }

    void liefereHier(GespeichertePosition geliefert) {
        hierGeliefert = true;
        BigDecimal menge = verrechenbar(geliefert);
        if (menge != null) {
            aufDiesemLieferschein = aufDiesemLieferschein.add(menge);
        }
    }

    /** {@code null}, wenn die Menge fehlt oder in einer anderen Einheit steht. */
    private BigDecimal verrechenbar(GespeichertePosition geliefert) {
        if (!Mengeneinheit.gleich(zeile.mengeneinheit(), geliefert.mengeneinheit())) {
            andereEinheit = true;
            return null;
        }
        BigDecimal menge = lesbar(geliefert.menge()).orElse(null);
        mengeUnklar |= menge == null;
        return menge;
    }

    GespeichertePosition zeile() {
        return zeile;
    }

    /** {@code null}, wenn sich die Zeile mit nichts vergleichen lässt. */
    Merkmal merkmal() {
        return merkmal;
    }

    /** {@code null}, wenn die bestellte Menge nicht lesbar ist. */
    BigDecimal bestellt() {
        return bestellt;
    }

    /** {@code null}, wenn kein anderer Lieferschein diesen Artikel nennt. */
    BigDecimal schonGeliefert() {
        return schonGeliefert;
    }

    boolean hierGeliefert() {
        return hierGeliefert;
    }

    boolean andereEinheit() {
        return andereEinheit;
    }

    boolean unklar() {
        return bestellt == null || mengeUnklar;
    }

    /** Geliefert minus bestellt; nur aufrufen, wenn nichts {@link #unklar} ist. */
    int vergleicheMitBestellung() {
        BigDecimal geliefert = schonGeliefert == null ? aufDiesemLieferschein : aufDiesemLieferschein.add(schonGeliefert);
        return geliefert.compareTo(bestellt);
    }

    /** Schon mit den anderen Lieferscheinen vollständig da. */
    boolean schonVollstaendig() {
        return !unklar() && !andereEinheit && schonGeliefert != null && schonGeliefert.compareTo(bestellt) >= 0;
    }
}
