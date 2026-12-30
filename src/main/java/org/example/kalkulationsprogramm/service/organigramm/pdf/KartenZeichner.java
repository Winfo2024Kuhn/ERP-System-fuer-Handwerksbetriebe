package org.example.kalkulationsprogramm.service.organigramm.pdf;

import java.util.List;

import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarteAnzeige;
import org.example.kalkulationsprogramm.service.organigramm.pdf.KartenText.Zeile;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfContentByte;

/** Zeichnet eine Karte: Fläche, Rand und mittig gesetzter Text. */
final class KartenZeichner {

    private static final double RUNDUNG_MM = 1.5;
    private static final double RAND_MM = 0.35;
    private static final double INNENABSTAND_MM = 1.5;
    /** Grundlinie innerhalb einer Zeile, gemessen von oben. */
    private static final double GRUNDLINIE = 0.88;

    private final Blatt blatt;
    private final PdfDesign design;
    private final double schriftPt;
    private final BaseFont normal = Blatt.schrift(false);
    private final BaseFont fett = Blatt.schrift(true);
    private final KartenText text = new KartenText((t, f, groesse) -> schrift(f).getWidthPoint(t, (float) groesse));

    KartenZeichner(Blatt blatt, PdfDesign design, double schriftPt) {
        this.blatt = blatt;
        this.design = design;
        this.schriftPt = schriftPt;
    }

    private BaseFont schrift(boolean istFett) {
        return istFett ? fett : normal;
    }

    void zeichne(OrganigrammKarteAnzeige k) {
        KartenFarben farben = KartenFarben.fuer(k.stil(), k.offen(), design);
        double f = blatt.f();
        PdfContentByte cb = blatt.leinwand();
        cb.saveState();
        cb.setColorFill(farben.flaeche());
        blatt.rechteck(k.x(), k.y(), k.breite(), k.hoehe(), RUNDUNG_MM * f);
        cb.fill();
        blatt.linie(farben.rand(), RAND_MM * f);
        if (farben.gestrichelt()) {
            blatt.gestrichelt(1.6 * f, 1.1 * f);
        }
        blatt.rechteck(k.x(), k.y(), k.breite(), k.hoehe(), RUNDUNG_MM * f);
        cb.stroke();
        schreibe(k, farben);
        cb.restoreState();
    }

    private void schreibe(OrganigrammKarteAnzeige k, KartenFarben farben) {
        double abstand = Math.min(INNENABSTAND_MM * blatt.f(), Math.min(k.breite(), k.hoehe()) / 6);
        double links = k.x() + abstand;
        double breite = k.breite() - 2 * abstand;
        double hoehe = k.hoehe() - 2 * abstand;
        List<Zeile> zeilen = text.setze(DruckbareZeichen.fuer(k.anzeigeName()), DruckbareZeichen.fuer(k.anzeigeRolle()),
                schriftPt, breite * Blatt.PUNKT_JE_MM, hoehe * Blatt.PUNKT_JE_MM);
        PdfContentByte cb = blatt.leinwand();
        // Große Schrift auf einer winzigen Karte darf nicht über die Nachbarn laufen
        cb.rectangle(blatt.x(k.x()), blatt.y(k.y() + k.hoehe()), Blatt.punkt(k.breite()), Blatt.punkt(k.hoehe()));
        cb.clip();
        cb.newPath();
        double oben = k.y() + (k.hoehe() - KartenText.hoehe(zeilen) / Blatt.PUNKT_JE_MM) / 2;
        for (Zeile z : zeilen) {
            BaseFont schrift = schrift(z.fett());
            double x = links + (breite - Blatt.textbreiteMm(z.text(), schrift, z.groesse())) / 2;
            double hoeheMm = z.hoehe() / Blatt.PUNKT_JE_MM;
            blatt.text(z.text(), schrift, z.groesse(), z.fett() ? farben.name() : farben.rolle(), x,
                    oben + hoeheMm * GRUNDLINIE);
            oben += hoeheMm;
        }
    }
}
