package org.example.kalkulationsprogramm.service.organigramm.pdf;

import java.awt.Color;
import java.util.List;

import org.example.kalkulationsprogramm.service.pdf.PdfDesign;

/** Lesbarkeit nach WCAG: Welche Schriftfarbe hat auf einer Fläche mindestens 4,5 : 1? Rein. */
final class Farbkontrast {

    static final double MINDESTENS = 4.5;
    /** Reihenfolge der Vorliebe. Schwarz oder Weiß erreicht auf jeder Farbe mindestens 4,58 : 1. */
    private static final List<Color> SCHRIFTEN = List.of(Color.WHITE, PdfDesign.TEXT_DUNKEL, Color.BLACK);

    private Farbkontrast() {
    }

    static Color schriftAuf(Color flaeche) {
        return SCHRIFTEN.stream().filter(s -> verhaeltnis(s, flaeche) >= MINDESTENS).findFirst().orElse(Color.BLACK);
    }

    /** Die Firmenfarbe als Schrift auf Weiß; ist sie dafür zu hell, die dunkle Textfarbe. */
    static Color alsSchriftAufWeiss(Color firmenfarbe) {
        return verhaeltnis(firmenfarbe, Color.WHITE) >= MINDESTENS ? firmenfarbe : PdfDesign.TEXT_DUNKEL;
    }

    static double verhaeltnis(Color a, Color b) {
        double hell = Math.max(helligkeit(a), helligkeit(b));
        double dunkel = Math.min(helligkeit(a), helligkeit(b));
        return (hell + 0.05) / (dunkel + 0.05);
    }

    private static double helligkeit(Color c) {
        return 0.2126 * linear(c.getRed()) + 0.7152 * linear(c.getGreen()) + 0.0722 * linear(c.getBlue());
    }

    private static double linear(int kanal) {
        double wert = kanal / 255d;
        return wert <= 0.04045 ? wert / 12.92 : Math.pow((wert + 0.055) / 1.055, 2.4);
    }
}
