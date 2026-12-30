package org.example.kalkulationsprogramm.service.organigramm.pdf;

import java.awt.Color;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.example.kalkulationsprogramm.service.organigramm.pdf.KartenText.Zeile;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.util.PdfSchriften;
import org.openpdf.text.pdf.BaseFont;

/** Kopf (Logo, Titel und Linie in Firmenfarbe) und Fußzeile (Firma, Datum). Alles wächst mit dem Blattfaktor. */
final class KopfUndFuss {

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final double RAND_MM = 10;
    private static final double LOGO_HOEHE_MM = 14;
    private static final double LOGO_BREITE_MM = 55;
    private static final double ABSTAND_MM = 6;
    private static final double LINIE_UNTEN_MM = 26;
    private static final double LINIE_STAERKE_MM = 0.6;
    private static final double TITEL_PT = 18;
    private static final double FUSS_PT = 8;

    private final Blatt blatt;
    private final PdfDesign design;

    KopfUndFuss(Blatt blatt, PdfDesign design) {
        this.blatt = blatt;
        this.design = design;
    }

    void zeichne(String titel, LocalDate datum) {
        double f = blatt.f();
        double rechts = blatt.breite() - RAND_MM * f;
        double x = RAND_MM * f;
        if (design.logo() != null) {
            x += blatt.bild(design.logo(), x, RAND_MM * f, LOGO_BREITE_MM * f, LOGO_HOEHE_MM * f) + ABSTAND_MM * f;
        }
        BaseFont titelSchrift = PdfSchriften.betreff(10, Color.BLACK).getCalculatedBaseFont(false);
        einzeilig(titel, titelSchrift, TITEL_PT * f, Farbkontrast.alsSchriftAufWeiss(design.akzent()), x, rechts - x,
                19.2 * f, false);

        blatt.leinwand().saveState();
        blatt.linie(design.akzent(), LINIE_STAERKE_MM * f);
        blatt.leinwand().moveTo(blatt.x(RAND_MM * f), blatt.y(LINIE_UNTEN_MM * f));
        blatt.leinwand().lineTo(blatt.x(rechts), blatt.y(LINIE_UNTEN_MM * f));
        blatt.leinwand().stroke();
        blatt.leinwand().restoreState();

        BaseFont klein = Blatt.schrift(false);
        double grundlinie = blatt.hoehe() - (RAND_MM + 0.5) * f;
        double halb = (rechts - RAND_MM * f) / 2;
        einzeilig(design.firmenname(), klein, FUSS_PT * f, PdfDesign.TEXT_GEDAEMPFT, RAND_MM * f, halb, grundlinie, false);
        einzeilig("Stand " + datum.format(DATUM), klein, FUSS_PT * f, PdfDesign.TEXT_GEDAEMPFT, rechts - halb, halb,
                grundlinie, true);
    }

    /** Eine Zeile, zu lange Texte werden wie auf den Karten kleiner und dann gekürzt. */
    private void einzeilig(String roh, BaseFont schrift, double groesse, Color farbe, double x, double breite, double y,
            boolean rechtsbuendig) {
        KartenText passend = new KartenText((t, fett, g) -> schrift.getWidthPoint(t, (float) g));
        List<Zeile> zeilen = passend.setze(DruckbareZeichen.fuer(roh), null, groesse, breite * Blatt.PUNKT_JE_MM,
                groesse * KartenText.ZEILENHOEHE);
        for (Zeile z : zeilen) {
            double versatz = rechtsbuendig ? breite - Blatt.textbreiteMm(z.text(), schrift, z.groesse()) : 0;
            blatt.text(z.text(), schrift, z.groesse(), farbe, x + versatz, y);
        }
    }
}
