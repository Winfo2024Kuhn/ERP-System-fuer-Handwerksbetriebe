package org.example.kalkulationsprogramm.service.organigramm.pdf;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Linie;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammVerbindung.Punkt;
import org.openpdf.text.pdf.PdfContentByte;

/** Zeichnet die Linienzüge aus dem Editor, Ecken leicht gerundet. */
final class LinienZeichner {

    /** slate-400. */
    static final Color FARBE = new Color(148, 163, 184);
    private static final double STAERKE_MM = 0.5;
    private static final double RUNDUNG_MM = 1.5;

    private final Blatt blatt;

    LinienZeichner(Blatt blatt) {
        this.blatt = blatt;
    }

    void zeichne(OrganigrammVerbindung v) {
        List<Punkt> punkte = ohneDoppelte(v.punkte());
        if (punkte.size() < 2) {
            return;
        }
        PdfContentByte cb = blatt.leinwand();
        cb.saveState();
        blatt.linie(FARBE, STAERKE_MM * blatt.f());
        if (v.linie() == Linie.GESTRICHELT) {
            blatt.gestrichelt(2 * blatt.f(), 1.4 * blatt.f());
        }
        cb.moveTo(blatt.x(punkte.getFirst().x()), blatt.y(punkte.getFirst().y()));
        for (int i = 1; i < punkte.size() - 1; i++) {
            ecke(cb, punkte.get(i - 1), punkte.get(i), punkte.get(i + 1));
        }
        cb.lineTo(blatt.x(punkte.getLast().x()), blatt.y(punkte.getLast().y()));
        cb.stroke();
        cb.restoreState();
    }

    /** Gerade bis kurz vor die Ecke, dann ein Bogen; nie mehr als die halbe Strecke zum Nachbarpunkt. */
    private void ecke(PdfContentByte cb, Punkt davor, Punkt ecke, Punkt danach) {
        double radius = Math.min(RUNDUNG_MM * blatt.f(), Math.min(abstand(davor, ecke), abstand(ecke, danach)) / 2);
        Punkt rein = richtung(ecke, davor, radius);
        Punkt raus = richtung(ecke, danach, radius);
        cb.lineTo(blatt.x(rein.x()), blatt.y(rein.y()));
        cb.curveTo(blatt.x(ecke.x()), blatt.y(ecke.y()), blatt.x(ecke.x()), blatt.y(ecke.y()), blatt.x(raus.x()),
                blatt.y(raus.y()));
    }

    private static Punkt richtung(Punkt von, Punkt nach, double laenge) {
        double anteil = laenge / abstand(von, nach);
        return new Punkt(von.x() + (nach.x() - von.x()) * anteil, von.y() + (nach.y() - von.y()) * anteil);
    }

    private static double abstand(Punkt a, Punkt b) {
        return Math.hypot(a.x() - b.x(), a.y() - b.y());
    }

    private static List<Punkt> ohneDoppelte(List<Punkt> punkte) {
        List<Punkt> ergebnis = new ArrayList<>();
        for (Punkt p : punkte) {
            if (ergebnis.isEmpty() || !ergebnis.getLast().equals(p)) {
                ergebnis.add(p);
            }
        }
        return ergebnis;
    }
}
