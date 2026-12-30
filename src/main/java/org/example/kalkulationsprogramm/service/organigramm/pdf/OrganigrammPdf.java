package org.example.kalkulationsprogramm.service.organigramm.pdf;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammAnzeige;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.util.PdfWriterFabrik;
import org.openpdf.text.Document;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Das Organigramm als PDF: genau eine Seite in echter Blattgröße (A4 bis A1), alles als Vektor. Zeichnet nur, was der
 * Editor festgelegt hat; geprüft ist der Inhalt schon ({@code OrganigrammPruefung}). Rein.
 */
public final class OrganigrammPdf {

    private OrganigrammPdf() {
    }

    /** @param datum steht in der Fußzeile */
    public static byte[] erzeuge(OrganigrammAnzeige inhalt, PdfDesign design, LocalDate datum) {
        ByteArrayOutputStream ziel = new ByteArrayOutputStream();
        Document dokument = new Document(Blatt.seite(inhalt.format(), inhalt.ausrichtung()), 0, 0, 0, 0);
        PdfWriter writer = PdfWriterFabrik.writer(dokument, ziel);
        dokument.addTitle(DruckbareZeichen.fuer(inhalt.titel()));
        dokument.open();
        // Sonst entsteht bei einem Blatt ohne Karten keine Seite
        writer.setPageEmpty(false);
        zeichne(new Blatt(writer.getDirectContent(), inhalt.format(), inhalt.ausrichtung()), inhalt, design, datum);
        dokument.close();
        return ziel.toByteArray();
    }

    private static void zeichne(Blatt blatt, OrganigrammAnzeige inhalt, PdfDesign design, LocalDate datum) {
        new KopfUndFuss(blatt, design).zeichne(inhalt.titel(), datum);
        LinienZeichner linien = new LinienZeichner(blatt);
        inhalt.verbindungen().forEach(linien::zeichne);
        // Karten zuletzt: Sie liegen über den Linien
        KartenZeichner karten = new KartenZeichner(blatt, design, inhalt.schriftPt());
        inhalt.karten().forEach(karten::zeichne);
    }
}
