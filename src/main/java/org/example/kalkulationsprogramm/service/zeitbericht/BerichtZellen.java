package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.openpdf.text.Font;
import org.openpdf.text.pdf.PdfPCell;

import java.awt.Color;

/**
 * Kompakte, einzeilige Tabellenzellen für den Mitarbeiter-Bericht. Sie halten die Gesamtübersicht auf einer Seite
 * und jeden Monat (31 Tage + Wochenzeilen) auf genau einer A4-Seite: kleine Schrift, wenig Innenabstand, kein
 * Zeilenumbruch (lange Texte werden vorher gekürzt).
 */
final class BerichtZellen {

    static final float SCHRIFT = 7.5f;
    private static final float ABSTAND = 2.4f;

    private BerichtZellen() {
    }

    static PdfPCell kopf(String text, PdfDesign design, int ausrichtung) {
        PdfPCell zelle = PdfBerichtBausteine.kopfZelle(text, design, ausrichtung);
        zelle.setPadding(ABSTAND + 0.6f);
        return zelle;
    }

    static PdfPCell zelle(String text, Color hintergrund, int ausrichtung) {
        return zelle(text, hintergrund, ausrichtung, PdfBerichtBausteine.schrift(SCHRIFT, Font.NORMAL,
                PdfDesign.TEXT_ZELLE));
    }

    static PdfPCell fett(String text, Color hintergrund, int ausrichtung) {
        return zelle(text, hintergrund, ausrichtung, PdfBerichtBausteine.schrift(SCHRIFT, Font.BOLD,
                PdfDesign.TEXT_DUNKEL));
    }

    static PdfPCell zelle(String text, Color hintergrund, int ausrichtung, Font schrift) {
        PdfPCell zelle = PdfBerichtBausteine.zelle(text, hintergrund, ausrichtung, schrift);
        zelle.setPadding(ABSTAND);
        zelle.setNoWrap(true);
        return zelle;
    }
}
