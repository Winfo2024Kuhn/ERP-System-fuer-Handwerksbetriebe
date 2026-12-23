package org.example.kalkulationsprogramm.service.regieberichtpdf;

import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.junit.jupiter.api.Test;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;

import java.awt.Color;

import static org.assertj.core.api.Assertions.assertThat;

class RegieberichtHinweiseTest {

    @Test
    void kurzhinweisTraegtDieFirmenfarbe() {
        PdfDesign design = PdfDesign.aus("#1d4ed8", null, "Musterbetrieb GmbH");

        PdfPCell zelle = RegieberichtHinweise.buildKurzHinweis(design).getRow(0).getCells()[0];

        assertThat(zelle.getPhrase().getContent()).isEqualTo("Die ausgewiesenen Zeiten entsprechen exakt den Zeiten, "
                + "die der Lohnabrechnung der eingesetzten Mitarbeiter zugrunde liegen.");
        assertThat(zelle.getPhrase().getFont().getColor()).isEqualTo(new Color(0x1d, 0x4e, 0xd8));
        assertThat(zelle.getBackgroundColor()).isEqualTo(design.akzentHell());
        assertThat(zelle.getBorder()).isEqualTo(Rectangle.LEFT);
    }

    @Test
    void verbindlichkeitshinweisHatTitelUndBegruendungInNeutralemGrau() {
        PdfPCell zelle = RegieberichtHinweise.buildVerbindlichkeitsHinweis().getRow(0).getCells()[0];

        assertThat(zelle.getCompositeElements()).hasSize(2);
        assertThat(((Paragraph) zelle.getCompositeElements().get(0)).getContent())
                .isEqualTo("Verbindlichkeit der ausgewiesenen Zeiten");
        assertThat(((Paragraph) zelle.getCompositeElements().get(1)).getContent())
                .startsWith("Die in diesem Regiebericht aufgeführten Arbeitszeiten stammen unmittelbar aus der")
                .contains("Lohnabrechnung", "GoBD-konforme Aufzeichnung")
                .endsWith("gültiger Nachweis der tatsächlich erbrachten Arbeitsleistung.");
        assertThat(zelle.getBackgroundColor()).isEqualTo(new Color(248, 250, 252));
    }
}
