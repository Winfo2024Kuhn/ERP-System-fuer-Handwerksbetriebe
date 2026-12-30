package org.example.kalkulationsprogramm.service.organigramm.pdf;

import java.util.ArrayList;
import java.util.List;

/**
 * Bringt Name und Rolle auf einer Karte unter: erst auf zwei Zeilen umbrechen, dann bis 70 % verkleinern, dann mit „…“
 * kürzen. Reicht die Höhe nicht, fällt zuerst Text der Rolle weg, zuletzt bleibt der Name in einer Zeile. Maße in Punkt. Rein.
 */
final class KartenText {

    /** Die Rolle hat 80 % der Größe des Namens. */
    static final double ROLLE_ANTEIL = 0.8;
    static final double ZEILENHOEHE = 1.2;
    private static final int ZEILEN = 2;
    private static final int KLEINSTE_PROZENT = 70;
    private static final int SCHRITT_PROZENT = 5;
    private static final String GEKUERZT = "…";

    /** Breite eines Textes in Punkt. */
    @FunctionalInterface
    interface Textbreite {
        double von(String text, boolean fett, double groesse);
    }

    /** Eine fertige Zeile; der Name ist fett, die Rolle nicht. */
    record Zeile(String text, double groesse, boolean fett) {

        double hoehe() {
            return groesse * ZEILENHOEHE;
        }
    }

    private final Textbreite textbreite;

    KartenText(Textbreite textbreite) {
        this.textbreite = textbreite;
    }

    List<Zeile> setze(String name, String rolle, double groesse, double breite, double hoehe) {
        for (int prozent = 100; prozent >= KLEINSTE_PROZENT; prozent -= SCHRITT_PROZENT) {
            List<Zeile> zeilen = ungekuerzt(name, rolle, groesse * prozent / 100, breite);
            if (zeilen != null && hoehe(zeilen) <= hoehe) {
                return zeilen;
            }
        }
        return gekuerzt(name, rolle, groesse * KLEINSTE_PROZENT / 100, breite, hoehe);
    }

    static double hoehe(List<Zeile> zeilen) {
        return zeilen.stream().mapToDouble(Zeile::hoehe).sum();
    }

    /** {@code null}, wenn Name oder Rolle in dieser Größe nicht in zwei Zeilen passt. */
    private List<Zeile> ungekuerzt(String name, String rolle, double groesse, double breite) {
        List<Zeile> oben = umbrochen(name, true, groesse, breite);
        List<Zeile> unten = umbrochen(rolle, false, groesse * ROLLE_ANTEIL, breite);
        if (oben.size() > ZEILEN || unten.size() > ZEILEN || !passt(oben, breite) || !passt(unten, breite)) {
            return null;
        }
        List<Zeile> alle = new ArrayList<>(oben);
        alle.addAll(unten);
        return alle;
    }

    private List<Zeile> gekuerzt(String name, String rolle, double groesse, double breite, double hoehe) {
        List<Zeile> ergebnis = List.of();
        int[][] versuche = { { ZEILEN, ZEILEN }, { ZEILEN, 1 }, { 1, 1 }, { ZEILEN, 0 }, { 1, 0 } };
        for (int[] versuch : versuche) {
            ergebnis = new ArrayList<>(hoechstens(versuch[0], umbrochen(name, true, groesse, breite), breite));
            ergebnis.addAll(hoechstens(ergebnis.isEmpty() ? 1 : versuch[1],
                    umbrochen(rolle, false, groesse * ROLLE_ANTEIL, breite), breite));
            if (hoehe(ergebnis) <= hoehe) {
                break;
            }
        }
        return ergebnis;
    }

    private List<Zeile> umbrochen(String text, boolean fett, double groesse, double breite) {
        List<Zeile> zeilen = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return zeilen;
        }
        StringBuilder zeile = new StringBuilder();
        for (String wort : text.strip().split("\\s++")) {
            if (!zeile.isEmpty() && textbreite.von(zeile + " " + wort, fett, groesse) > breite) {
                zeilen.add(new Zeile(zeile.toString(), groesse, fett));
                zeile.setLength(0);
            }
            zeile.append(zeile.isEmpty() ? "" : " ").append(wort);
        }
        zeilen.add(new Zeile(zeile.toString(), groesse, fett));
        return zeilen;
    }

    private boolean passt(List<Zeile> zeilen, double breite) {
        return zeilen.stream().allMatch(z -> textbreite.von(z.text(), z.fett(), z.groesse()) <= breite);
    }

    /** Behält {@code anzahl} Zeilen; die letzte trägt „…“, wenn Text wegfällt. Zu breite Zeilen werden gekürzt. */
    private List<Zeile> hoechstens(int anzahl, List<Zeile> zeilen, double breite) {
        List<Zeile> behalten = new ArrayList<>();
        for (int i = 0; i < Math.min(anzahl, zeilen.size()); i++) {
            Zeile z = zeilen.get(i);
            boolean textFaelltWeg = i == anzahl - 1 && zeilen.size() > anzahl;
            behalten.add(new Zeile(kuerze(z, textFaelltWeg, breite), z.groesse(), z.fett()));
        }
        return behalten;
    }

    private String kuerze(Zeile z, boolean textFaelltWeg, double breite) {
        if (!textFaelltWeg && textbreite.von(z.text(), z.fett(), z.groesse()) <= breite) {
            return z.text();
        }
        String rest = z.text();
        while (!rest.isEmpty() && textbreite.von(rest + GEKUERZT, z.fett(), z.groesse()) > breite) {
            rest = rest.substring(0, rest.length() - 1).stripTrailing();
        }
        return rest + GEKUERZT;
    }
}
