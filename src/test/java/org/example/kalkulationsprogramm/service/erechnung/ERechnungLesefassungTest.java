package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung.Grund;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung.NichtUmwandelbar;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ERechnungLesefassungTest {

    private final ERechnungLesefassung lesefassung = new ERechnungLesefassung();

    @TempDir
    Path temp;

    private byte[] muster(String datei) throws IOException {
        try (var in = getClass().getResourceAsStream("/erechnung/" + datei)) {
            return in.readAllBytes();
        }
    }

    private Grund grundFuer(byte[] xml) {
        NichtUmwandelbar fehler = catchThrowableOfType(NichtUmwandelbar.class, () -> lesefassung.erzeuge(xml));
        assertThat(fehler).as("Umwandlung muss scheitern").isNotNull();
        return fehler.grund();
    }

    @ParameterizedTest
    @ValueSource(strings = { "xrechnung-cii.xml", "xrechnung-ubl.xml" })
    @DisplayName("CII und UBL: lesbares PDF 1.x mit den Rechnungsdaten und dem Vermerk auf jeder Seite")
    void erzeugtPdfMitVermerkAufJederSeite(String datei) throws Exception {
        byte[] pdf = lesefassung.erzeuge(muster(datei));

        assertThat(new String(pdf, 0, 7, StandardCharsets.ISO_8859_1)).startsWith("%PDF-1.");
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            assertThat(dokument.getNumberOfPages()).isPositive();
            PDFTextStripper leser = new PDFTextStripper();
            for (int seite = 1; seite <= dokument.getNumberOfPages(); seite++) {
                leser.setStartPage(seite);
                leser.setEndPage(seite);
                assertThat(leser.getText(dokument).replaceAll("\\s+", " "))
                        .as("Vermerk auf Seite %s", seite)
                        .contains(ERechnungLesefassung.VERMERK);
            }
            String alles = new PDFTextStripper().getText(dokument);
            assertThat(alles).contains("Musterlieferant GmbH", "Max Mustermann", "Müllerstraße", "Würzburg",
                    "Schweißdraht", "357,00");
        }
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(dokument).replaceAll("\\s+", " ");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "xrechnung-cii.xml", "xrechnung-ubl.xml", "xrechnung-ubl-werkstatt.xml" })
    @DisplayName("Kompakt für den Ordner: eine A4-Seite mit „Seite 1 von 1“")
    void eineSeite(String datei) throws Exception {
        byte[] pdf = lesefassung.erzeuge(muster(datei));

        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            assertThat(dokument.getNumberOfPages()).isEqualTo(1);
            assertThat(dokument.getPage(0).getMediaBox().getWidth()).isCloseTo(595f, within(1f));
            assertThat(dokument.getPage(0).getMediaBox().getHeight()).isCloseTo(842f, within(1f));
        }
        assertThat(text(pdf)).contains("Seite 1 von 1");
    }

    @Test
    @DisplayName("Alles Nötige steht drauf: Parteien, Daten, Positionen, Summen, Bankverbindung, Bedingungen")
    void vollstaendig() throws Exception {
        String text = text(lesefassung.erzeuge(muster("xrechnung-ubl-werkstatt.xml")));

        assertThat(text).contains("Rechnung", "WS-2026-0042", "02.12.2026", "16.12.2026", "01.12.2026",
                "Musterwerkstatt GmbH", "Werkstattstraße 5", "97000 Großmusterhausen", "DE123456789",
                "Schlosserei Max Mustermann", "97070 Würzburg", "Kundennummer", "K-10042",
                "Ölwechsel mit Filter", "Motoröl 5W-30, 4,5 Liter", "inkl. Altölentsorgung",
                "Kennzeichen: WÜ-XX 1234", "Fahrgestellnummer: WDUMMY00000000001", "Hersteller: Muster & Söhne",
                "2,5", "Std", "90,76", "36,98", "226,90", "5,90", "5,04",
                "Nettobetrag", "274,82", "19 % USt", "52,22", "Gesamtbetrag", "327,04 EUR",
                "SEPA-Überweisung", "DE02 1203 0000 0000 2020 51", "BYLADEM1001",
                "2 % Skonto bei Zahlung innerhalb von 7 Tagen", "Zahlbar bis 16.12.2026 ohne Abzug.",
                "Fahrzeug: Transporter Muster 2.0", "Nächste Hauptuntersuchung: 06/2027", "Wir wünschen gute Fahrt.");
        assertThat(text).doesNotContain("#ZZZ#", "#AAI#", "#SKONTO#", "H87", "HUR");
    }

    @Test
    @DisplayName("Viele Positionen: mehrere Seiten, Tabellenkopf und Vermerk auf jeder, „Seite x von y“ stimmt")
    void vielePositionen() throws Exception {
        StringBuilder zeilen = new StringBuilder();
        for (int nr = 1; nr <= 120; nr++) {
            zeilen.append("""
                    <cac:InvoiceLine><cbc:ID>%d</cbc:ID><cbc:InvoicedQuantity unitCode="H87">1</cbc:InvoicedQuantity>
                    <cbc:LineExtensionAmount>1.00</cbc:LineExtensionAmount>
                    <cac:Item><cbc:Name>Musterartikel Nummer %d</cbc:Name></cac:Item>
                    <cac:Price><cbc:PriceAmount>1.00</cbc:PriceAmount></cac:Price></cac:InvoiceLine>
                    """.formatted(nr, nr));
        }
        String xml = new String(muster("xrechnung-ubl.xml"), StandardCharsets.UTF_8);
        xml = xml.substring(0, xml.indexOf("<cac:InvoiceLine>")) + zeilen + "</ubl:Invoice>";

        byte[] pdf = lesefassung.erzeuge(xml.getBytes(StandardCharsets.UTF_8));

        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            int seiten = dokument.getNumberOfPages();
            assertThat(seiten).isBetween(2, 4);
            PDFTextStripper leser = new PDFTextStripper();
            for (int seite = 1; seite <= seiten; seite++) {
                leser.setStartPage(seite);
                leser.setEndPage(seite);
                String text = leser.getText(dokument).replaceAll("\\s+", " ");
                assertThat(text).contains(ERechnungLesefassung.VERMERK, "Seite " + seite + " von " + seiten);
                if (seite < seiten) {
                    assertThat(text).contains("Bezeichnung", "Einzelpreis");
                }
            }
            assertThat(new PDFTextStripper().getText(dokument)).contains("Musterartikel Nummer 120", "357,00");
        }
    }

    @Test
    @DisplayName("Druckbar und lochbar: links 25 mm frei, nichts näher als 10 mm am Blattrand")
    void raender() throws Exception {
        byte[] pdf = lesefassung.erzeuge(muster("xrechnung-ubl-werkstatt.xml"));
        float[] grenzen = { Float.MAX_VALUE, Float.MAX_VALUE, 0f, 0f }; // links, oben, rechts, unten
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            new PDFTextStripper() {
                @Override
                protected void processTextPosition(org.apache.pdfbox.text.TextPosition zeichen) {
                    if (zeichen.getUnicode().isBlank()) {
                        return;
                    }
                    grenzen[0] = Math.min(grenzen[0], zeichen.getXDirAdj());
                    grenzen[1] = Math.min(grenzen[1], zeichen.getYDirAdj() - zeichen.getHeightDir());
                    grenzen[2] = Math.max(grenzen[2], zeichen.getXDirAdj() + zeichen.getWidthDirAdj());
                    grenzen[3] = Math.max(grenzen[3], zeichen.getYDirAdj());
                }
            }.getText(dokument);
        }
        float mm = 72f / 25.4f;
        assertThat(grenzen[0]).as("Heftrand links").isGreaterThanOrEqualTo(25f * mm - 0.5f);
        assertThat(grenzen[1]).as("Rand oben").isGreaterThanOrEqualTo(10f * mm);
        assertThat(grenzen[2]).as("Rand rechts").isLessThanOrEqualTo(595f - 10f * mm);
        assertThat(grenzen[3]).as("Rand unten").isLessThanOrEqualTo(842f - 10f * mm);
    }

    @Test
    @DisplayName("Abweichender Zahlbetrag: Brutto, Anzahlung und „Zu zahlen“ stehen getrennt da")
    void anzahlung() throws Exception {
        String xml = new String(muster("xrechnung-ubl.xml"), StandardCharsets.UTF_8).replace(
                "<cbc:PayableAmount currencyID=\"EUR\">357.00</cbc:PayableAmount>",
                "<cbc:PrepaidAmount currencyID=\"EUR\">100.00</cbc:PrepaidAmount>"
                        + "<cbc:PayableAmount currencyID=\"EUR\">257.00</cbc:PayableAmount>");

        String text = text(lesefassung.erzeuge(xml.getBytes(StandardCharsets.UTF_8)));

        assertThat(text).contains("Bruttobetrag 357,00", "Bereits gezahlt -100,00", "Zu zahlen 257,00 EUR");
    }

    @Test
    @DisplayName("XML-Wurzel ohne jeden Rechnungsinhalt ist keine E-Rechnung")
    void leereRechnung() {
        String xml = "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"/>";

        assertThat(grundFuer(xml.getBytes(StandardCharsets.UTF_8))).isEqualTo(Grund.KEINE_E_RECHNUNG);
    }

    @Test
    @DisplayName("Skript-Text in der Rechnung bleibt Text; überlange Wörter sprengen das Blatt nicht")
    void boeseInhalte() throws Exception {
        String xml = new String(muster("xrechnung-ubl.xml"), StandardCharsets.UTF_8)
                .replace("Flachstahl 40 x 8 mm, Länge 6 m, feuerverzinkt",
                        "&lt;script&gt;alert(1)&lt;/script&gt; " + "X".repeat(600));

        byte[] pdf = lesefassung.erzeuge(xml.getBytes(StandardCharsets.UTF_8));

        assertThat(text(pdf)).contains("<script>alert(1)</script>");
        try (PDDocument dokument = Loader.loadPDF(pdf)) {
            assertThat(dokument.getNumberOfPages()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("Der Vermerk lautet wörtlich wie vereinbart")
    void vermerkText() {
        assertThat(ERechnungLesefassung.VERMERK)
                .isEqualTo("Lesefassung, erzeugt aus der E-Rechnung. Maßgeblich ist die XML-Datei.");
    }

    @Test
    @DisplayName("Aus einer Datei: gleiche Umwandlung, die XML bleibt unverändert")
    void ausDatei() throws Exception {
        Path xml = temp.resolve("rechnung.xml");
        byte[] vorher = muster("xrechnung-ubl.xml");
        Files.write(xml, vorher);

        byte[] pdf = lesefassung.erzeuge(xml);

        assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        assertThat(Files.readAllBytes(xml)).isEqualTo(vorher);
    }

    @Test
    @DisplayName("Fehlende Datei: keine E-Rechnung")
    void fehlendeDatei() {
        NichtUmwandelbar fehler = catchThrowableOfType(NichtUmwandelbar.class,
                () -> lesefassung.erzeuge(temp.resolve("fehlt.xml")));
        assertThat(fehler.grund()).isEqualTo(Grund.KEINE_E_RECHNUNG);
    }

    @Test
    @DisplayName("XXE: DOCTYPE mit externer Entity wird abgelehnt, bevor irgendetwas umgewandelt wird")
    void xxe() throws Exception {
        Path geheim = temp.resolve("geheim.txt");
        Files.writeString(geheim, "GEHEIMER-INHALT");
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE Invoice [<!ENTITY xxe SYSTEM "%s">]>
                <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"><ID>&xxe;</ID></Invoice>
                """.formatted(geheim.toUri());

        assertThat(grundFuer(xml.getBytes(StandardCharsets.UTF_8))).isEqualTo(Grund.KEINE_E_RECHNUNG);
    }

    @Test
    @DisplayName("Billion Laughs: verschachtelte Entities werden abgelehnt")
    void billionLaughs() {
        String xml = """
                <?xml version="1.0"?>
                <!DOCTYPE lolz [
                  <!ENTITY lol "lol">
                  <!ENTITY lol2 "&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;">
                  <!ENTITY lol3 "&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;">
                  <!ENTITY lol4 "&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;&lol3;">
                ]>
                <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"><ID>&lol4;</ID></Invoice>
                """;

        assertThat(grundFuer(xml.getBytes(StandardCharsets.UTF_8))).isEqualTo(Grund.KEINE_E_RECHNUNG);
    }

    @Test
    @DisplayName("DOCTYPE in UTF-16 versteckt: wird trotzdem abgelehnt")
    void doctypeInUtf16() {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-16\"?><!DOCTYPE Invoice [<!ENTITY a \"b\">]>"
                + "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"><ID>&a;</ID></Invoice>";

        assertThat(grundFuer(xml.getBytes(StandardCharsets.UTF_16))).isEqualTo(Grund.KEINE_E_RECHNUNG);
    }

    @Test
    @DisplayName("Harmlose einfache DOCTYPE-Zeile: ebenfalls abgelehnt (eine E-Rechnung hat keine)")
    void einfacheDoctype() {
        String xml = "<?xml version=\"1.0\"?><!DOCTYPE Invoice>"
                + "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"><ID>1</ID></Invoice>";

        assertThat(grundFuer(xml.getBytes(StandardCharsets.UTF_8))).isEqualTo(Grund.KEINE_E_RECHNUNG);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "kein xml",
            "<html><body><script>alert(1)</script></body></html>",
            "<Bestellung><ID>1</ID></Bestellung>",
            "<Invoice><ID>'; DROP TABLE lieferant_dokument; --</ID>",
            "%PDF-1.7 das ist ein PDF mit falscher Endung" })
    @DisplayName("Keine E-Rechnung: leer, kein XML, anderes Wurzelelement, kaputt")
    void keineERechnung(String inhalt) {
        assertThat(grundFuer(inhalt.getBytes(StandardCharsets.UTF_8))).isEqualTo(Grund.KEINE_E_RECHNUNG);
    }

    @Test
    @DisplayName("Wurzelelement Invoice in fremdem Namensraum ist keine E-Rechnung")
    void fremderNamensraum() {
        String xml = "<Invoice xmlns=\"urn:example:irgendwas\"><ID>1</ID></Invoice>";

        assertThat(grundFuer(xml.getBytes(StandardCharsets.UTF_8))).isEqualTo(Grund.KEINE_E_RECHNUNG);
    }

    @Test
    @DisplayName("Mehr als 10 MB: zu groß, ohne die Datei zu lesen")
    void zuGross() throws Exception {
        byte[] gross = new byte[(int) ERechnungLesefassung.MAX_BYTES + 1];
        Arrays.fill(gross, (byte) ' ');
        assertThat(grundFuer(gross)).isEqualTo(Grund.ZU_GROSS);

        Path datei = temp.resolve("gross.xml");
        Files.write(datei, gross);
        NichtUmwandelbar fehler = catchThrowableOfType(NichtUmwandelbar.class, () -> lesefassung.erzeuge(datei));
        assertThat(fehler.grund()).isEqualTo(Grund.ZU_GROSS);
    }

    @Test
    @DisplayName("Fehlermeldung nennt nur den Grund, nie Inhalte der Rechnung")
    void meldungOhneInhalt() {
        NichtUmwandelbar fehler = catchThrowableOfType(NichtUmwandelbar.class,
                () -> lesefassung.erzeuge("<Bestellung>Max Mustermann</Bestellung>".getBytes(StandardCharsets.UTF_8)));

        assertThat(fehler.getMessage()).doesNotContain("Mustermann");
    }

    @Test
    @DisplayName("Skonto 0 % / 0 Tage steht nicht auf dem Blatt; die übrigen Bedingungen bleiben")
    void leeresSkontoNichtGedruckt() throws Exception {
        String xml = new String(muster("xrechnung-ubl-werkstatt.xml"), StandardCharsets.UTF_8)
                .replace("#SKONTO#TAGE=7#PROZENT=2.00#", "#SKONTO#TAGE=0#PROZENT=0.00#");

        String text = text(lesefassung.erzeuge(xml.getBytes(StandardCharsets.UTF_8)));

        assertThat(text).doesNotContain("Skonto", "#SKONTO#").contains("Zahlbar bis 16.12.2026 ohne Abzug.");
    }

    @Test
    @DisplayName("Sehr viele Positionen: nach 2.000 ist Schluss, ein Hinweis verweist auf die XML; Summen stehen trotzdem da")
    void obergrenzeFuerPositionen() throws Exception {
        StringBuilder zeilen = new StringBuilder();
        for (int nr = 1; nr <= 2003; nr++) {
            zeilen.append("<cac:InvoiceLine><cbc:ID>").append(nr).append("</cbc:ID>")
                    .append("<cbc:InvoicedQuantity unitCode=\"H87\">1</cbc:InvoicedQuantity>")
                    .append("<cbc:LineExtensionAmount>1.00</cbc:LineExtensionAmount>")
                    .append("<cac:Item><cbc:Name>Musterartikel Nummer ").append(nr).append("</cbc:Name></cac:Item>")
                    .append("</cac:InvoiceLine>");
        }
        String xml = new String(muster("xrechnung-ubl.xml"), StandardCharsets.UTF_8);
        xml = xml.substring(0, xml.indexOf("<cac:InvoiceLine>")) + zeilen + "</ubl:Invoice>";

        String text = text(lesefassung.erzeuge(xml.getBytes(StandardCharsets.UTF_8)));

        assertThat(text).contains("Musterartikel Nummer 2000", "3 weitere Positionen stehen nur in der XML-Datei",
                "Gesamtbetrag", "357,00");
        assertThat(text).doesNotContain("Musterartikel Nummer 2001", "Musterartikel Nummer 2003");
    }
}
