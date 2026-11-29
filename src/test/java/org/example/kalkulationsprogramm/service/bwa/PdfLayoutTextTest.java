package org.example.kalkulationsprogramm.service.bwa;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Ergebnis;
import org.example.kalkulationsprogramm.service.bwa.SummenSaldenTextLeser.Zeile;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Erzeugt eine erfundene Summen- und Saldenliste als PDF (Proportionalschrift, rechtsbündige
 * Beträge wie bei DATEV) und prüft, dass Spalten den Weg durch PDFBox überstehen.
 */
class PdfLayoutTextTest {

    private static final PDType1Font SCHRIFT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final float GROESSE = 7f;
    /** Rechte Kanten der Spalten in Punkt: EB, Monat Soll/Haben, kum. Soll/Haben, Saldo. */
    private static final float EB = 330, MS = 420, MH = 500, KS = 580, KH = 650, SALDO = 740;

    private static void links(PDPageContentStream s, float x, float y, String text) throws IOException {
        s.beginText();
        s.setFont(SCHRIFT, GROESSE);
        s.newLineAtOffset(x, y);
        s.showText(text);
        s.endText();
    }

    private static void rechts(PDPageContentStream s, float kante, float y, String text) throws IOException {
        links(s, kante - SCHRIFT.getStringWidth(text) / 1000 * GROESSE, y, text);
    }

    private static byte[] saldenliste(StandardProtectionPolicy schutz) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage seite = new PDPage(new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()));
            doc.addPage(seite);
            try (PDPageContentStream s = new PDPageContentStream(doc, seite)) {
                float y = 560;
                links(s, 40, y, "Muster Metallbau GmbH");
                links(s, 300, y, "Summen und Salden (pro Monat) Juli 2026");
                y -= 20;
                links(s, 40, y, "Konto Beschriftung");
                rechts(s, EB, y, "EB-Wert");
                rechts(s, 460, y, "Jul 2026");
                rechts(s, 615, y, "kum. Werte");
                rechts(s, SALDO, y, "Saldo");
                y -= 10;
                rechts(s, MS, y, "Soll");
                rechts(s, MH, y, "Haben");
                rechts(s, KS, y, "Soll");
                rechts(s, KH, y, "Haben");
                y -= 14;
                rechts(s, 70, y, "4100");
                links(s, 76, y, "LÖHNE UND GEHÄLTER");
                rechts(s, MS, y, "9.000,00");
                rechts(s, KS, y, "60.000,00");
                rechts(s, SALDO, y, "60.000,00");
                links(s, SALDO + 3, y, "S");
                y -= 10;
                rechts(s, 70, y, "4230");
                links(s, 76, y, "HEIZUNG");
                rechts(s, KS, y, "800,00");
                rechts(s, SALDO, y, "800,00");
                links(s, SALDO + 3, y, "S");
                y -= 10;
                rechts(s, 70, y, "4360");
                links(s, 76, y, "VERSICHERUNGEN MIT SEHR LANGER BEZEICHNUNG WWW");
                rechts(s, MS, y, "1.111,11");
                rechts(s, KS, y, "4.200,00");
                rechts(s, SALDO, y, "4.200,00");
                links(s, SALDO + 3, y, "S");
                y -= 10;
                rechts(s, 70, y, "4510");
                links(s, 76, y, "KFZ-STEUERN");
                rechts(s, MH, y, "50,00");
                rechts(s, KS, y, "300,00");
                rechts(s, KH, y, "50,00");
                rechts(s, SALDO, y, "250,00");
                links(s, SALDO + 3, y, "S");
            }
            if (schutz != null) {
                doc.protect(schutz);
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static Zeile zeile(Ergebnis ergebnis, String konto) {
        return ergebnis.zeilen().stream().filter(z -> z.konto().equals(konto)).findFirst().orElseThrow();
    }

    @Test
    void spaltenUeberstehenDenWegDurchPdfBox() throws IOException {
        Ergebnis ergebnis = SummenSaldenTextLeser.lies(PdfLayoutText.lies(saldenliste(null)));

        assertThat(ergebnis.dokumentArt()).isEqualTo(BwaDokumentArt.SUMMEN_SALDEN);
        assertThat(ergebnis.monat()).isEqualTo(7);
        assertThat(ergebnis.jahr()).isEqualTo(2026);
        assertThat(ergebnis.spaltenErkannt()).isTrue();
        assertThat(ergebnis.zeilen()).extracting(Zeile::konto).containsExactly("4100", "4230", "4360", "4510");

        Zeile versicherung = zeile(ergebnis, "4360");
        assertThat(versicherung.bezeichnung()).isEqualTo("VERSICHERUNGEN MIT SEHR LANGER BEZEICHNUNG WWW");
        assertThat(versicherung.betragMonat()).isEqualByComparingTo("1111.11");
        assertThat(versicherung.betragKumuliert()).isEqualByComparingTo("4200.00");

        Zeile heizung = zeile(ergebnis, "4230");
        assertThat(heizung.betragMonat()).isEqualByComparingTo("0");
        assertThat(heizung.betragKumuliert()).isEqualByComparingTo("800.00");

        Zeile kfz = zeile(ergebnis, "4510");
        assertThat(kfz.betragMonat()).isEqualByComparingTo("-50.00");
        assertThat(kfz.betragKumuliert()).isEqualByComparingTo("250.00");
    }

    @Test
    void kaputteDateiErgibtLeerenText() {
        assertThat(PdfLayoutText.lies("%PDF-1.7 kaputt".getBytes())).isEmpty();
        assertThat(PdfLayoutText.lies(new byte[0])).isEmpty();
        assertThat(PdfLayoutText.lies(null)).isEmpty();
    }

    @Test
    void zuGrosseDateiWirdNichtGeoeffnet() {
        assertThat(PdfLayoutText.lies(new byte[(int) PdfLayoutText.MAX_BYTES + 1])).isEmpty();
    }

    @Test
    void passwortgeschuetztOhnePasswortErgibtLeerenText() throws IOException {
        AccessPermission rechte = new AccessPermission();
        StandardProtectionPolicy schutz = new StandardProtectionPolicy("eigentuemer", "nutzer", rechte);
        schutz.setEncryptionKeyLength(128);
        assertThat(PdfLayoutText.lies(saldenliste(schutz))).isEmpty();
    }
}
