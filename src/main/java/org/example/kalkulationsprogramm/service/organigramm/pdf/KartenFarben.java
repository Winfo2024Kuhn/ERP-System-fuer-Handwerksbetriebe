package org.example.kalkulationsprogramm.service.organigramm.pdf;

import java.awt.Color;

import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Stil;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;

/**
 * Farben einer Karte je Aussehen ({@code docs/organigramm-api.md}, „Aussehen“).
 *
 * @param gestrichelt offene Stellen haben einen gestrichelten Rand
 */
record KartenFarben(Color flaeche, Color rand, Color name, Color rolle, boolean gestrichelt) {

    /** slate-400. */
    private static final Color RAND_GRAU = new Color(148, 163, 184);
    /** slate-600, auf Weiß und auf der hellen Tönung gut lesbar. */
    private static final Color ROLLE = new Color(71, 85, 105);

    static KartenFarben fuer(Stil stil, boolean offen, PdfDesign design) {
        if (offen) {
            return new KartenFarben(Color.WHITE, PdfDesign.TEXT_GEDAEMPFT, ROLLE, ROLLE, true);
        }
        return switch (stil) {
            case KRAEFTIG -> {
                Color schrift = Farbkontrast.schriftAuf(design.akzent());
                yield new KartenFarben(design.akzent(), design.akzent(), schrift, schrift, false);
            }
            case HELL -> new KartenFarben(design.akzentHell(), design.akzent(), PdfDesign.TEXT_DUNKEL, ROLLE, false);
            case SCHLICHT -> new KartenFarben(Color.WHITE, RAND_GRAU, PdfDesign.TEXT_DUNKEL, ROLLE, false);
        };
    }
}
