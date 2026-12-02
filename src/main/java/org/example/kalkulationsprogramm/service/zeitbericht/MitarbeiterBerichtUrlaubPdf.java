package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.service.UrlaubstageRechner;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.pdf.PdfPTable;

import java.awt.Color;
import java.math.BigDecimal;

import static org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine.kopfZelle;
import static org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine.schrift;
import static org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine.zelle;

/**
 * Urlaub im Mitarbeiter-Bericht, immer in Tagen: die Urlaubstabelle und die Texte für Tagesanteile.
 *
 * <p>Die Tabelle zeigt alle Bausteine des Urlaubskontos, damit sie nachrechenbar aufgeht:
 * Anspruch + Übertrag Vorjahr + Korrektur − Verfallen − Genommen − Geplant = Rest
 * (der Rest wird wie im Urlaubskonto nie negativ).
 */
final class MitarbeiterBerichtUrlaubPdf {

    private static final BigDecimal HALB = new BigDecimal("0.5");

    private MitarbeiterBerichtUrlaubPdf() {
    }

    static PdfPTable tabelle(Urlaubskonto u, PdfDesign design) {
        String[] titel = {"Anspruch", "Übertrag Vorjahr", "Korrektur", "Verfallen", "Genommen", "Geplant", "Rest"};
        String[] werte = {tage(u.jahresanspruch()), tage(u.uebertrag()), korrektur(u.korrektur()),
            tage(u.verfallen()), tage(u.genommen()), tage(u.geplant()), rest(u)};
        PdfPTable tabelle = new PdfPTable(titel.length);
        tabelle.setWidthPercentage(100);
        for (String t : titel) {
            tabelle.addCell(kopfZelle(t, design, Element.ALIGN_CENTER));
        }
        for (int i = 0; i < werte.length; i++) {
            Font schrift = schrift(9.5f, i == werte.length - 1 ? Font.BOLD : Font.NORMAL, PdfDesign.TEXT_DUNKEL);
            tabelle.addCell(zelle(werte[i], Color.WHITE, Element.ALIGN_CENTER, schrift));
        }
        return tabelle;
    }

    /** Rest wie im Urlaubskonto (nie unter 0); ist mehr genommen als da war, steht das dabei. */
    static String rest(Urlaubskonto u) {
        BigDecimal roh = u.jahresanspruch().add(u.uebertrag()).subtract(u.verfallen()).add(u.korrektur())
                .subtract(u.genommen()).subtract(u.geplant());
        String rest = tage(u.verbleibend());
        return roh.signum() < 0 ? rest + " (überzogen: " + tage(roh.negate()) + " Tage)" : rest;
    }

    /** „1 Tag“, „½ Tag“, sonst „1,5 Tage“; leer bei 0. */
    static String tagesanteil(BigDecimal anteil) {
        if (anteil == null || anteil.signum() == 0) {
            return "";
        }
        if (anteil.compareTo(BigDecimal.ONE) == 0) {
            return "1 Tag";
        }
        if (anteil.compareTo(HALB) == 0) {
            return "½ Tag";
        }
        return UrlaubstageRechner.formatTage(anteil) + " Tage";
    }

    /** „30“, „12,5“ – Urlaubstage ohne überflüssige Nachkommastellen. */
    static String tage(BigDecimal tage) {
        return UrlaubstageRechner.formatTage(tage == null ? BigDecimal.ZERO : tage);
    }

    /** Korrektur mit Vorzeichen: „+17“, „-3,5“, „0“. */
    static String korrektur(BigDecimal tage) {
        BigDecimal wert = tage == null ? BigDecimal.ZERO : tage;
        return BerichtStunden.vorzeichen(wert.signum()) + tage(wert.abs());
    }
}
