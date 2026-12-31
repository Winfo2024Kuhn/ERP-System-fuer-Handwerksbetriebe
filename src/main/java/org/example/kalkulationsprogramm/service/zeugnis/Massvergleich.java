package org.example.kalkulationsprogramm.service.zeugnis;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.service.zeugnis.Erzeugnis.Form;
import org.example.kalkulationsprogramm.service.zeugnis.MerkmalsVergleich.Gleich;

/**
 * Sind zwei Abmessungen dieselbe, nur anders geschrieben? Rein.
 *
 * <ul>
 * <li>Fehlt hinten ein Maß, stört das nicht: „50x5“ und „50x5x6000“. Die Reihenfolge der Kanten zählt nicht.</li>
 * <li>Gleichseitige Profile werden oft kurz geschrieben: „Winkel 60x60x5“ ist „Winkel 60x5“. Bei Flachstahl und
 * Blech sind das zwei verschiedene Maße.</li>
 * <li>Die Länge gehört nicht zum Querschnitt. Sind zwei Längen verschieden, ist es dasselbe Material, aber vielleicht
 * eine andere Position.</li>
 * </ul>
 */
final class Massvergleich {

    private static final Set<Form> GLEICHSEITIG = EnumSet.of(Form.WINKEL, Form.QUADRATROHR, Form.VIERKANT,
            Form.TPROFIL);
    /** Ein Maß beschreibt den ganzen Querschnitt. */
    private static final Set<Form> EIN_MASS = EnumSet.of(Form.RUND, Form.VIERKANT, Form.SECHSKANT, Form.HEA, Form.HEB,
            Form.HEM, Form.IPE, Form.INP, Form.UPROFIL);
    /** Ab hier ist das zweite von zwei Maßen eine Länge. */
    private static final BigDecimal SICHER_LAENGE = new BigDecimal(1000);

    private Massvergleich() {
    }

    /** @param laenge {@code null} = unbekannt */
    private record Masse(List<BigDecimal> querschnitt, BigDecimal laenge) {
    }

    static Gleich vergleiche(Erzeugnis x, Erzeugnis y) {
        if (x.masse().isEmpty() || y.masse().isEmpty()) {
            return Gleich.UNBEKANNT;
        }
        Form form = form(x.form(), y.form());
        Masse a = zerlege(x.masse(), form);
        Masse b = zerlege(y.masse(), form);
        if (!gleicherQuerschnitt(a.querschnitt(), b.querschnitt())) {
            // Ohne Form könnte es ein gleichseitiges Profil sein.
            return form == null && gleicherQuerschnitt(ohneZweiteKante(x.masse()), ohneZweiteKante(y.masse()))
                    ? Gleich.UNBEKANNT : Gleich.NEIN;
        }
        return a.laenge() != null && b.laenge() != null && !a.laenge().equals(b.laenge()) ? Gleich.UNBEKANNT : Gleich.JA;
    }

    /** Die Form, nach der beide gelesen werden; steht sie nur auf einer Seite, gilt sie für beide. */
    private static Form form(Form a, Form b) {
        return a == null || b != null && GLEICHSEITIG.contains(b) ? b : a;
    }

    private static Masse zerlege(List<BigDecimal> masse, Form form) {
        List<BigDecimal> kanten = form != null && GLEICHSEITIG.contains(form) ? ohneZweiteKante(masse) : masse;
        if (form == null || form == Form.BLECH || kanten.size() < 2) {
            return new Masse(kanten, null);
        }
        BigDecimal letztes = kanten.getLast();
        List<BigDecimal> davor = kanten.subList(0, kanten.size() - 1);
        boolean amGroessten = letztes.compareTo(Collections.max(davor)) > 0;
        boolean querschnittVollstaendig = davor.size() > 1 || EIN_MASS.contains(form)
                || letztes.compareTo(SICHER_LAENGE) >= 0;
        return amGroessten && querschnittVollstaendig ? new Masse(davor, letztes) : new Masse(kanten, null);
    }

    /** 60x60x5 → 60x5; 60x40x5 bleibt. */
    private static List<BigDecimal> ohneZweiteKante(List<BigDecimal> masse) {
        if (masse.size() < 2 || !masse.get(0).equals(masse.get(1))) {
            return masse;
        }
        List<BigDecimal> kurz = new ArrayList<>(masse);
        kurz.remove(1);
        return kurz;
    }

    private static boolean gleicherQuerschnitt(List<BigDecimal> a, List<BigDecimal> b) {
        int gemeinsam = Math.min(a.size(), b.size());
        return a.subList(0, gemeinsam).stream().sorted().toList().equals(b.subList(0, gemeinsam).stream().sorted().toList());
    }
}
