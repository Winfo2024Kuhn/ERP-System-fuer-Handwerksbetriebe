package org.example.kalkulationsprogramm.service.textbezug;

import java.io.IOException;
import java.nio.file.Path;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Kleine Test-PDFs: je Seite ein Text, Zeilen mit {@code \n} getrennt. Nur erfundene Inhalte. */
public final class TestRechnungPdf {

    private TestRechnungPdf() {
    }

    public static Path schreibe(Path datei, String... seiten) throws IOException {
        try (PDDocument dokument = baue(seiten)) {
            dokument.save(datei.toFile());
        }
        return datei;
    }

    public static Path schreibeMitPasswort(Path datei, String... seiten) throws IOException {
        try (PDDocument dokument = baue(seiten)) {
            dokument.protect(new StandardProtectionPolicy("besitzer", "geheim", new AccessPermission()));
            dokument.save(datei.toFile());
        }
        return datei;
    }

    private static PDDocument baue(String... seiten) throws IOException {
        PDDocument dokument = new PDDocument();
        for (String text : seiten) {
            PDPage seite = new PDPage();
            dokument.addPage(seite);
            if (text.isEmpty()) {
                continue;
            }
            try (PDPageContentStream inhalt = new PDPageContentStream(dokument, seite)) {
                inhalt.beginText();
                inhalt.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                inhalt.setLeading(16);
                inhalt.newLineAtOffset(50, 700);
                for (String zeile : text.split("\n")) {
                    inhalt.showText(zeile);
                    inhalt.newLine();
                }
                inhalt.endText();
            }
        }
        return dokument;
    }
}
