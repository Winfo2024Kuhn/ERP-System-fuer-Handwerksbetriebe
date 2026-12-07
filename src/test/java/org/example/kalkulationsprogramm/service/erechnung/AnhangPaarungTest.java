package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.example.kalkulationsprogramm.service.erechnung.AnhangPaarung.Anhang;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnhangPaarungTest {

    @TempDir
    Path temp;

    private Anhang xml(long id, String name, String inhalt) throws IOException {
        Path pfad = temp.resolve(id + "_" + name);
        Files.writeString(pfad, inhalt, StandardCharsets.UTF_8);
        return new Anhang(id, name, pfad);
    }

    private Anhang ublXml(long id, String name, String nummer) throws IOException {
        return xml(id, name, """
                <?xml version="1.0" encoding="UTF-8"?>
                <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
                    xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2">
                  <cbc:CustomizationID>urn:cen.eu:en16931:2017</cbc:CustomizationID>
                  <cbc:ID>%s</cbc:ID>
                </Invoice>
                """.formatted(nummer));
    }

    private Anhang pdf(long id, String name, String... seitenTexte) throws IOException {
        Path pfad = temp.resolve(id + "_" + name);
        try (PDDocument dokument = new PDDocument()) {
            for (String text : seitenTexte) {
                PDPage seite = new PDPage();
                dokument.addPage(seite);
                try (PDPageContentStream inhalt = new PDPageContentStream(dokument, seite)) {
                    inhalt.beginText();
                    inhalt.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    inhalt.newLineAtOffset(50, 700);
                    inhalt.showText(text);
                    inhalt.endText();
                }
            }
            dokument.save(pfad.toFile());
        }
        return new Anhang(id, name, pfad);
    }

    @Test
    @DisplayName("Rechnungsnummer im PDF-Dateinamen gewinnt")
    void nummerImDateinamen() throws IOException {
        Anhang xml = ublXml(1, "rechnung.xml", "2026-0814");
        Anhang agb = pdf(2, "AGB.pdf", "Allgemeine Bedingungen");
        Anhang rechnung = pdf(3, "ReNr. 2026-0814.pdf", "Rechnung");

        assertThat(AnhangPaarung.findePdf(xml, List.of(agb, rechnung), 1)).isEqualTo(rechnung);
    }

    @Test
    @DisplayName("Fehlerfall 2 PDFs + 1 XML: Nummer nur im PDF-Text -> die Rechnung wird gefunden")
    void nummerNurImPdfText() throws IOException {
        Anhang xml = ublXml(1, "xrechnung.xml", "RE-2026-0814");
        Anhang agb = pdf(2, "AGB.pdf", "Allgemeine Bedingungen der Musterlieferant GmbH");
        Anhang rechnung = pdf(3, "Beleg.pdf", "Rechnung Nr. RE-2026-0814 an Max Mustermann");

        assertThat(AnhangPaarung.findePdf(xml, List.of(agb, rechnung), 1)).isEqualTo(rechnung);
    }

    @Test
    @DisplayName("Nummer steht in zwei PDFs -> nicht eindeutig, keine Zuordnung")
    void nummerInMehrerenPdfs() throws IOException {
        Anhang xml = ublXml(1, "xrechnung.xml", "RE-2026-0814");
        Anhang lieferschein = pdf(2, "Lieferschein.pdf", "Lieferschein zur Rechnung RE-2026-0814");
        Anhang rechnung = pdf(3, "Beleg.pdf", "Rechnung Nr. RE-2026-0814");

        assertThat(AnhangPaarung.findePdf(xml, List.of(lieferschein, rechnung), 1)).isNull();
    }

    @Test
    @DisplayName("Nummer erst auf Seite 4 -> wird nicht mehr gelesen (Seitenlimit)")
    void nurErsteSeiten() throws IOException {
        Anhang xml = ublXml(1, "xrechnung.xml", "RE-2026-0814");
        Anhang agb = pdf(2, "AGB.pdf", "Bedingungen");
        Anhang lang = pdf(3, "Beleg.pdf", "eins", "zwei", "drei", "Rechnung RE-2026-0814");

        assertThat(AnhangPaarung.findePdf(xml, List.of(agb, lang), 1)).isNull();
    }

    @Test
    @DisplayName("Sehr kurze Nummer wird im Text nicht gesucht (zu viele Zufallstreffer)")
    void kurzeNummerNichtImText() throws IOException {
        Anhang xml = ublXml(1, "xrechnung.xml", "12");
        Anhang agb = pdf(2, "AGB.pdf", "Bedingungen");
        Anhang rechnung = pdf(3, "Beleg.pdf", "Rechnung 12 vom 12.12.2026");

        assertThat(AnhangPaarung.findePdf(xml, List.of(agb, rechnung), 1)).isNull();
    }

    @Test
    @DisplayName("Rückfall: genau 1 PDF + 1 XML sind ein Paar, auch ohne Nummer")
    void genauEinPdfUndEineXml() throws IOException {
        Anhang xml = xml(1, "daten.xml", "<irgendwas/>");
        Anhang einzige = pdf(2, "Scan.pdf", "ohne Nummer");

        assertThat(AnhangPaarung.findePdf(xml, List.of(einzige), 1)).isEqualTo(einzige);
    }

    @Test
    @DisplayName("1 PDF + 2 XML ohne Treffer -> kein Paar")
    void einPdfZweiXmlOhneTreffer() throws IOException {
        Anhang xml = ublXml(1, "a.xml", "RE-2026-0001");
        Anhang einzige = pdf(2, "Scan.pdf", "ohne Nummer");

        assertThat(AnhangPaarung.findePdf(xml, List.of(einzige), 2)).isNull();
    }

    @Test
    @DisplayName("Keine freie PDF -> kein Paar")
    void keinePdf() throws IOException {
        assertThat(AnhangPaarung.findePdf(ublXml(1, "a.xml", "RE-1"), List.of(), 1)).isNull();
    }

    @Test
    @DisplayName("Kaputte PDF stört nicht: Text gilt als leer")
    void kaputtePdf() throws IOException {
        Anhang xml = ublXml(1, "xrechnung.xml", "RE-2026-0814");
        Path kaputt = temp.resolve("kaputt.pdf");
        Files.writeString(kaputt, "%PDF-1.7 kein echtes PDF");
        Anhang rechnung = pdf(3, "Beleg.pdf", "Rechnung RE-2026-0814");

        assertThat(AnhangPaarung.findePdf(xml, List.of(new Anhang(2L, "kaputt.pdf", kaputt), rechnung), 1))
                .isEqualTo(rechnung);
    }

    @Test
    @DisplayName("PDF ohne Datei auf der Platte stört nicht")
    void pdfOhneDatei() throws IOException {
        Anhang xml = ublXml(1, "xrechnung.xml", "RE-2026-0814");
        Anhang fehlt = new Anhang(2L, "fehlt.pdf", temp.resolve("gibt-es-nicht.pdf"));
        Anhang ohnePfad = new Anhang(4L, "ohne.pdf", null);
        Anhang rechnung = pdf(3, "Beleg.pdf", "Rechnung RE-2026-0814");

        assertThat(AnhangPaarung.findePdf(xml, List.of(fehlt, ohnePfad, rechnung), 1)).isEqualTo(rechnung);
    }

    @Test
    @DisplayName("CII: Rechnungsnummer ist die ID des Dokuments, nicht die des Profils davor")
    void rechnungsnummerCii() throws IOException {
        Path cii = temp.resolve("cii.xml");
        try (var in = getClass().getResourceAsStream("/erechnung/xrechnung-cii.xml")) {
            Files.copy(in, cii);
        }
        assertThat(AnhangPaarung.rechnungsnummer(cii)).isEqualTo("RE-2026-0814");
    }

    @Test
    @DisplayName("UBL: Rechnungsnummer ist die ID direkt unter Invoice")
    void rechnungsnummerUbl() throws IOException {
        Path ubl = temp.resolve("ubl.xml");
        try (var in = getClass().getResourceAsStream("/erechnung/xrechnung-ubl.xml")) {
            Files.copy(in, ubl);
        }
        assertThat(AnhangPaarung.rechnungsnummer(ubl)).isEqualTo("RE-2026-0915");
    }

    @Test
    @DisplayName("Rechnungsnummer: fehlende, kaputte oder bösartige XML ergibt null")
    void rechnungsnummerUnlesbar() throws IOException {
        assertThat(AnhangPaarung.rechnungsnummer(null)).isNull();
        assertThat(AnhangPaarung.rechnungsnummer(temp.resolve("fehlt.xml"))).isNull();
        assertThat(AnhangPaarung.rechnungsnummer(xml(1, "kaputt.xml", "<Invoice><ID>1").pfad())).isNull();
        assertThat(AnhangPaarung.rechnungsnummer(xml(2, "leer.xml", "<Invoice/>").pfad())).isNull();
        String xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE Invoice [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <Invoice><ID>&xxe;</ID></Invoice>
                """;
        assertThat(AnhangPaarung.rechnungsnummer(xml(3, "xxe.xml", xxe).pfad())).isNull();
    }

    @Test
    @DisplayName("Nummer aus den Geschäftsdaten: Dateiname, dann Text, dann Rückfall")
    void findePdfZurNummer() throws IOException {
        Anhang agb = pdf(2, "AGB.pdf", "Bedingungen");
        Anhang rechnung = pdf(3, "Beleg.pdf", "Rechnung RE-2026-0814");

        assertThat(AnhangPaarung.findePdfZurNummer("RE-2026-0814", List.of(agb, rechnung), false))
                .isEqualTo(rechnung);
        assertThat(AnhangPaarung.findePdfZurNummer(null, List.of(agb), true)).isEqualTo(agb);
        assertThat(AnhangPaarung.findePdfZurNummer(" ", List.of(agb, rechnung), false)).isNull();
        assertThat(AnhangPaarung.findePdfZurNummer("RE-9", List.of(), true)).isNull();
    }

    @Test
    @DisplayName("Dateiendung entscheidet über PDF/XML, ohne Rücksicht auf Groß-/Kleinschreibung")
    void endungen() {
        assertThat(new Anhang(1L, "A.PDF", null).istPdf()).isTrue();
        assertThat(new Anhang(1L, "a.Xml", null).istXml()).isTrue();
        assertThat(new Anhang(1L, null, null).istPdf()).isFalse();
        assertThat(new Anhang(1L, null, null).istXml()).isFalse();
        assertThat(new Anhang(1L, "a.xml.pdf", null).istXml()).isFalse();
    }
}
