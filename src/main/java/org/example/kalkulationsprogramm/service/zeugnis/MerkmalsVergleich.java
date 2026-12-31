package org.example.kalkulationsprogramm.service.zeugnis;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.PositionsVergleich;
import org.example.kalkulationsprogramm.service.PositionsVergleich.Merkmal;
import org.example.kalkulationsprogramm.service.zeugnis.Erzeugnis.Form;

/**
 * Beschreiben zwei Zeilen dasselbe Erzeugnis? Vergleicht Charge, Artikelnummer, Werkstoff, Abmessung und Form. Zwei
 * vorhandene, verschiedene Werte widersprechen sich, ein fehlender nie. Rein.
 *
 * <p>Im Zeugnis kann die Artikelnummer die des Herstellers sein. Stimmt die Charge, stört eine andere Nummer deshalb
 * nicht; sonst ist sie ein Widerspruch. Weicht bei gleicher Charge nur die Abmessung ab, soll jemand nachsehen:
 * Sie kann falsch gelesen oder anders geschrieben sein.
 */
final class MerkmalsVergleich {

    /** Ab diesem Anteil gemeinsamer Wörter ist eine Position ein Vorschlag wert. */
    private static final double AEHNLICH_AB = 0.6;

    private MerkmalsVergleich() {
    }

    /** Wie sicher es dasselbe ist, aufsteigend. */
    enum Grad {
        WIDERSPRUCH,
        NICHTS,
        /** Reicht nur für einen Vorschlag. */
        AEHNLICH,
        /** Werkstoff, Abmessung und Form stimmen. */
        ERZEUGNIS,
        ARTIKELNUMMER,
        CHARGE;

        boolean reichtFuerAutomatik() {
            return compareTo(ERZEUGNIS) >= 0;
        }

        boolean reichtFuerVorschlag() {
            return compareTo(AEHNLICH) >= 0;
        }
    }

    /**
     * @param punkte ordnet Vorschläge gleichen Grades: gleiche Menge und ähnlicher Text zuerst
     */
    record Ergebnis(Grad grad, double punkte) {
    }

    /** Eine Zeile, einmal zerlegt und dann mit vielen anderen verglichen. */
    record Vergleichbar(GespeichertePosition zeile, Erzeugnis erzeugnis, Merkmal merkmal) {

        static Vergleichbar von(GespeichertePosition p) {
            return new Vergleichbar(p, Erzeugnis.von(p),
                    PositionsVergleich.merkmal(p.externeArtikelnummer(), p.bezeichnung(), p.menge())
                            .orElseGet(() -> new Merkmal(null, Set.of(), p.menge())));
        }
    }

    static Ergebnis vergleiche(GespeichertePosition a, GespeichertePosition b) {
        return vergleiche(Vergleichbar.von(a), Vergleichbar.von(b));
    }

    static Ergebnis vergleiche(Vergleichbar a, Vergleichbar b) {
        double text = PositionsVergleich.aehnlichkeit(a.merkmal().woerter(), b.merkmal().woerter());
        return new Ergebnis(grad(a.erzeugnis(), b.erzeugnis(), a.merkmal(), b.merkmal(), text),
                text + (gleicheMenge(a.zeile().menge(), b.zeile().menge()) ? 1 : 0));
    }

    private static Grad grad(Erzeugnis x, Erzeugnis y, Merkmal m, Merkmal n, double text) {
        Gleich charge = x.chargen().isEmpty() || y.chargen().isEmpty() ? Gleich.UNBEKANNT
                : Gleich.wenn(!Collections.disjoint(x.chargen(), y.chargen()));
        Gleich nummer = m.artikelnummer() == null || n.artikelnummer() == null ? Gleich.UNBEKANNT
                : Gleich.wenn(m.artikelnummer().equals(n.artikelnummer()));
        Gleich werkstoff = werkstoff(x, y);
        Gleich masse = Massvergleich.vergleiche(x, y);
        Gleich form = form(x.form(), y.form());
        if (charge == Gleich.NEIN || werkstoff == Gleich.NEIN || form == Gleich.NEIN
                || charge != Gleich.JA && (nummer == Gleich.NEIN || masse == Gleich.NEIN)) {
            return Grad.WIDERSPRUCH;
        }
        if (masse == Gleich.NEIN) {
            return Grad.AEHNLICH;
        }
        if (charge == Gleich.JA) {
            return Grad.CHARGE;
        }
        if (nummer == Gleich.JA) {
            return Grad.ARTIKELNUMMER;
        }
        if (werkstoff == Gleich.JA && masse == Gleich.JA && form == Gleich.JA) {
            return Grad.ERZEUGNIS;
        }
        long gleiche = List.of(werkstoff, masse, form).stream().filter(g -> g == Gleich.JA).count();
        return gleiche >= 2 || masse == Gleich.JA || text >= AEHNLICH_AB ? Grad.AEHNLICH : Grad.NICHTS;
    }

    enum Gleich {
        JA, NEIN, UNBEKANNT;

        static Gleich wenn(boolean gleich) {
            return gleich ? JA : NEIN;
        }
    }

    /** „S235JR“ und „S235JR+AR“ sind gleich. „1.4301“ und „X5CrNi18-10“ lassen sich nicht vergleichen. */
    private static Gleich werkstoff(Erzeugnis x, Erzeugnis y) {
        if (x.werkstoff() == null || y.werkstoff() == null || x.istWerkstoffnummer() != y.istWerkstoffnummer()) {
            return Gleich.UNBEKANNT;
        }
        return Gleich.wenn(x.werkstoff().startsWith(y.werkstoff()) || y.werkstoff().startsWith(x.werkstoff()));
    }

    /** „Rohr“ allein sagt nicht, welches. */
    private static Gleich form(Form a, Form b) {
        if (a == null || b == null) {
            return Gleich.UNBEKANNT;
        }
        if (a == b) {
            return Gleich.JA;
        }
        return istRohr(a) && istRohr(b) && (a == Form.ROHR || b == Form.ROHR) ? Gleich.UNBEKANNT : Gleich.NEIN;
    }

    private static boolean istRohr(Form form) {
        return form == Form.ROHR || form == Form.QUADRATROHR || form == Form.RECHTECKROHR;
    }

    private static boolean gleicheMenge(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.signum() != 0 && a.abs().compareTo(b.abs()) == 0;
    }
}
