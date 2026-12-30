package org.example.kalkulationsprogramm.service.organigramm.pdf;

import java.awt.Color;

import org.example.kalkulationsprogramm.domain.OrganigrammAusrichtung;
import org.example.kalkulationsprogramm.domain.OrganigrammFormat;
import org.example.kalkulationsprogramm.util.PdfSchriften;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfContentByte;

/**
 * Zeichenfläche in Millimetern mit Ursprung oben links, wie im Editor. Rechnet auf die PDF-Seite um (Punkt, Ursprung
 * unten links). {@code f} ist der Blattfaktor: 1 bei A4, 2,83 bei A1.
 */
final class Blatt {

    static final double PUNKT_JE_MM = 72 / 25.4;

    private final PdfContentByte leinwand;
    private final double breite;
    private final double hoehe;
    private final double f;

    Blatt(PdfContentByte leinwand, OrganigrammFormat format, OrganigrammAusrichtung ausrichtung) {
        this.leinwand = leinwand;
        this.breite = format.breite(ausrichtung);
        this.hoehe = format.hoehe(ausrichtung);
        this.f = format.faktor();
    }

    static Rectangle seite(OrganigrammFormat format, OrganigrammAusrichtung ausrichtung) {
        return new Rectangle(punkt(format.breite(ausrichtung)), punkt(format.hoehe(ausrichtung)));
    }

    double breite() {
        return breite;
    }

    double hoehe() {
        return hoehe;
    }

    double f() {
        return f;
    }

    PdfContentByte leinwand() {
        return leinwand;
    }

    static float punkt(double mm) {
        return (float) (mm * PUNKT_JE_MM);
    }

    float x(double mm) {
        return punkt(mm);
    }

    float y(double mm) {
        return punkt(hoehe - mm);
    }

    void linie(Color farbe, double staerkeMm) {
        leinwand.setColorStroke(farbe);
        leinwand.setLineWidth(punkt(staerkeMm));
    }

    void gestrichelt(double strichMm, double lueckeMm) {
        leinwand.setLineDash(punkt(strichMm), punkt(lueckeMm), 0);
    }

    /** Pfad eines Rechtecks mit runden Ecken; der Aufrufer füllt oder zieht ihn. */
    void rechteck(double x, double y, double b, double h, double radius) {
        leinwand.roundRectangle(x(x), y(y + h), punkt(b), punkt(h), punkt(Math.min(radius, Math.min(b, h) / 2)));
    }

    static BaseFont schrift(boolean fett) {
        return PdfSchriften.brieftext(10, fett ? Font.BOLD : Font.NORMAL, Color.BLACK).getCalculatedBaseFont(false);
    }

    /** Text mit linkem Rand {@code x} und Grundlinie {@code y}; nur Zeichen aus {@link DruckbareZeichen}. */
    void text(String text, BaseFont schrift, double groessePt, Color farbe, double x, double y) {
        leinwand.beginText();
        leinwand.setFontAndSize(schrift, (float) groessePt);
        leinwand.setColorFill(farbe);
        leinwand.setTextMatrix(x(x), y(y));
        leinwand.showText(text);
        leinwand.endText();
    }

    static double textbreiteMm(String text, BaseFont schrift, double groessePt) {
        return schrift.getWidthPoint(text, (float) groessePt) / PUNKT_JE_MM;
    }

    /** Bild in ein Feld einpassen: links, senkrecht mittig, Seitenverhältnis bleibt. @return Breite in Millimetern */
    double bild(Image vorlage, double x, double y, double maxBreite, double maxHoehe) {
        Image bild = Image.getInstance(vorlage);
        bild.scaleToFit(punkt(maxBreite), punkt(maxHoehe));
        double h = bild.getScaledHeight() / PUNKT_JE_MM;
        bild.setAbsolutePosition(x(x), y(y + (maxHoehe + h) / 2));
        leinwand.addImage(bild);
        return bild.getScaledWidth() / PUNKT_JE_MM;
    }
}
