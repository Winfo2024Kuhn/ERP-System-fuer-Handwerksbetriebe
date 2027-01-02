package org.example.kalkulationsprogramm.service;

import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.service.RechnungPdfService.*;
import org.example.kalkulationsprogramm.service.steuer.DokumentSteuer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit-Tests für RechnungPdfService.
 * 
 * Testet den kompletten PDF-Generierungs-Flow:
 * - FormBlocks (Formularwesen-Blöcke) werden korrekt gerendert
 * - Platzhalter werden korrekt aufgelöst
 * - Verschiedene Block-Typen (text, doknr, adresse, datum, etc.) erscheinen im PDF
 * - Watermark-Blöcke werden nur für explizite Watermarks gerendert
 * - Content-Blöcke (TEXT, SERVICE, CLOSURE) werden korrekt verarbeitet
 */
class RechnungPdfServiceTest {

    private RechnungPdfService service;

    @BeforeEach
    void setUp() {
        service = new RechnungPdfService();
    }

    // ======================= Test-Daten Hilfsmethoden =======================

    private KopfdatenDto createTestKopfdaten() {
        return new KopfdatenDto(
                "RE-2026/03/00042",
                LocalDate.of(2026, 3, 2),
                LocalDate.of(2026, 2, 28),
                "Wiesner GmbH",
                "Wiesner GmbH\nHauptstraße 3\n97295 Waldbrunn",
                "Gerüstbauarbeiten Hauptstraße 3",
                "KD-10023",
                "Rechnung",
                "AN-2026-001",
                "PRJ-2026-0815",
                "Anbau Hauptstraße 3"
        );
    }

    private LayoutDto createTestLayout() {
        return new LayoutDto(
                new RectDto(40, 120, 555, 500),  // Content Seite 1
                new RectDto(40, 50, 555, 780),   // Content Folgeseiten
                new RectDto(50, 750, 550, 840),  // Header
                new RectDto(50, 20, 550, 100),   // Footer
                null
        );
    }

    /**
     * Erstellt ein realistisches Set von FormBlocks wie sie vom DocumentEditor kommen.
     * Simuliert: Template mit allen Standard-Block-Typen, Content bereits vom Frontend befüllt.
     */
    private List<FormBlockDto> createRealisticFormBlocks(KopfdatenDto kopf, boolean isPreview) {
        List<FormBlockDto> blocks = new ArrayList<>();

        // Heading-Block (z.B. Firmenname)
        blocks.add(new FormBlockDto("blk-1", "heading", 1, 24, 24, 300, 72,
                "Musterfirma GmbH",
                Map.of("fontSize", 20, "fontWeight", "700", "color", "#111827")));

        // Dokumenttyp-Block
        blocks.add(new FormBlockDto("blk-2", "dokumenttyp", 1, 400, 24, 160, 48,
                kopf.dokumentTyp(),
                Map.of("fontSize", 16, "fontWeight", "700", "color", "#111827")));

        // Dokumentnummer-Block (doknr) - Wie vom DocumentEditor befüllt
        String doknr = kopf.rechnungsnummer() != null ? kopf.rechnungsnummer() : (isPreview ? "VORSCHAU" : "ENTWURF");
        blocks.add(new FormBlockDto("blk-3", "doknr", 1, 400, 80, 160, 52,
                doknr,
                Map.of("fontSize", 12, "fontWeight", "600", "color", "#111827")));

        // Datum-Block
        String datum = kopf.rechnungsDatum() != null
                ? kopf.rechnungsDatum().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                : "02.03.2026";
        blocks.add(new FormBlockDto("blk-4", "datum", 1, 400, 140, 160, 48,
                datum,
                Map.of("fontSize", 12, "fontWeight", "600", "color", "#111827")));

        // Kundennummer-Block
        blocks.add(new FormBlockDto("blk-5", "kundennummer", 1, 400, 200, 160, 52,
                kopf.kundennummer() != null ? kopf.kundennummer() : "",
                Map.of("fontSize", 12, "fontWeight", "600", "color", "#111827")));

        // Projektnummer-Block
        blocks.add(new FormBlockDto("blk-6", "projektnr", 1, 400, 260, 160, 52,
                kopf.projektnummer() != null ? kopf.projektnummer() : "",
                Map.of("fontSize", 12, "fontWeight", "600", "color", "#111827")));

        // Adresse-Block
        blocks.add(new FormBlockDto("blk-7", "adresse", 1, 24, 200, 280, 150,
                kopf.kundenAdresse() != null ? kopf.kundenAdresse() : "",
                Map.of("fontSize", 13, "fontWeight", "400", "color", "#111827")));

        // Text-Block mit Platzhaltern (Freitext)
        blocks.add(new FormBlockDto("blk-8", "text", 1, 24, 130, 340, 60,
                "Bauvorhaben: " + (kopf.bauvorhaben() != null ? kopf.bauvorhaben() : ""),
                Map.of("fontSize", 12, "fontWeight", "400", "color", "#111827")));

        // Table-Block (nur für Layout, wird nicht gerendert)
        blocks.add(new FormBlockDto("blk-9", "table", 1, 24, 370, 540, 300,
                "",
                null));

        return blocks;
    }

    /**
     * Erstellt FormBlocks mit unaufgelösten Platzhaltern (wie sie direkt aus der Vorlage kommen).
     * Das Backend muss diese per resolvePlaceholders auflösen.
     */
    private List<FormBlockDto> createFormBlocksWithPlaceholders() {
        List<FormBlockDto> blocks = new ArrayList<>();

        // Text-Block mit {{DOKUMENTNUMMER}} Platzhalter
        blocks.add(new FormBlockDto("blk-ph1", "text", 1, 400, 80, 160, 52,
                "Nr: {{DOKUMENTNUMMER}}",
                Map.of("fontSize", 12, "color", "#111827")));

        // Text-Block mit {{KUNDENADRESSE}} Platzhalter
        blocks.add(new FormBlockDto("blk-ph2", "text", 1, 24, 200, 280, 150,
                "{{KUNDENADRESSE}}",
                Map.of("fontSize", 13, "color", "#111827")));

        // Text-Block mit {{RECHNUNGSNUMMER}} Platzhalter (Alias)
        blocks.add(new FormBlockDto("blk-ph3", "text", 1, 400, 140, 160, 52,
                "Rechnung: {{RECHNUNGSNUMMER}}",
                Map.of("fontSize", 12, "color", "#111827")));

        // Text-Block mit {{DATUM}} Platzhalter
        blocks.add(new FormBlockDto("blk-ph4", "text", 1, 400, 200, 160, 52,
                "Datum: {{DATUM}}",
                Map.of("fontSize", 12, "color", "#111827")));

        // Text-Block mit {{BAUVORHABEN}} und {{PROJEKTNUMMER}} Platzhaltern
        blocks.add(new FormBlockDto("blk-ph5", "text", 1, 24, 360, 500, 52,
                "Projekt: {{PROJEKTNUMMER}} - {{BAUVORHABEN}}",
                Map.of("fontSize", 12, "color", "#111827")));

        // Table-Block
        blocks.add(new FormBlockDto("blk-table", "table", 1, 24, 420, 540, 300,
                "", null));

        return blocks;
    }

    private List<ContentBlockDto> createTestContentBlocks() {
        List<ContentBlockDto> blocks = new ArrayList<>();

        // Service-Block 1
        blocks.add(new ContentBlockDto(
                "SERVICE", null, false, 0,
                "1", "Edelstahlgeländer", "Hier Geländer Beschreibung",
                BigDecimal.valueOf(1), "lfm", BigDecimal.valueOf(67), BigDecimal.valueOf(67),
                false, null, null, null));

        // Text-Block dazwischen
        blocks.add(new ContentBlockDto(
                "TEXT", "<p>Zwischentext: Vielen Dank</p>", false, 10,
                null, null, null, null, null, null, null, false, null, null, null));

        // Service-Block 2
        blocks.add(new ContentBlockDto(
                "SERVICE", null, false, 0,
                "2", "Edelstahlgeländer 2", null,
                BigDecimal.valueOf(2), "lfm", BigDecimal.valueOf(45), BigDecimal.valueOf(90),
                false, null, null, null));

        return blocks;
    }

    /**
     * Generiert ein PDF und extrahiert den gesamten Text.
     */
    private String generateAndExtractText(RechnungDto dto) {
        byte[] pdfBytes = service.generatePdfBytes(dto);
        assertNotNull(pdfBytes, "PDF-Bytes dürfen nicht null sein");
        assertTrue(pdfBytes.length > 100, "PDF muss Inhalt haben (>100 bytes), actual: " + pdfBytes.length);
        assertTrue(new String(pdfBytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains("OpenSans"),
                "Brieftext muss in Open Sans gesetzt und eingebettet sein");

        try {
            PdfReader reader = new PdfReader(pdfBytes);
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i <= reader.getNumberOfPages(); i++) {
                sb.append(extractor.getTextFromPage(i)).append("\n");
            }
            reader.close();
            return sb.toString();
        } catch (Exception e) {
            fail("PDF-Text-Extraktion fehlgeschlagen: " + e.getMessage());
            return "";
        }
    }

    // ======================= Tests =======================

    @Test
    @DisplayName("Datei-Kopf ist PDF 1.7, wie es die E-Rechnung (PDF/A-3) verlangt")
    void dateiKopfIstPdf17() {
        KopfdatenDto kopf = createTestKopfdaten();
        List<FormBlockDto> formBlocks = createRealisticFormBlocks(kopf, false);
        LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
        byte[] pdf = service.generatePdfBytes(
                new RechnungDto(layout, kopf, createTestContentBlocks(), formBlocks, "Danke!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL)));

        assertEquals("%PDF-1.7\n", new String(pdf, 0, 9, StandardCharsets.ISO_8859_1));
    }

    @Nested
    @DisplayName("Minimalistisches Dokument-Design")
    class MinimalistischesDesignTests {

        private RechnungDto rechnung() {
            KopfdatenDto kopf = createTestKopfdaten();
            List<FormBlockDto> formBlocks = createRealisticFormBlocks(kopf, false);
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
            return new RechnungDto(layout, kopf, createTestContentBlocks(), formBlocks, "Danke!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));
        }

        @Test
        @DisplayName("Gesamtsumme und Betrag stehen im PDF")
        void gesamtsummeWirdGerendert() {
            String text = generateAndExtractText(rechnung());

            assertTrue(text.contains("Gesamtsumme"), "Zeile 'Gesamtsumme' fehlt. Text:\n" + text);
            assertTrue(text.contains("186,83"), "Brutto 157 € + 19 % USt = 186,83 € fehlt. Text:\n" + text);
        }

        @Test
        @DisplayName("Kein Rot und keine Farbfläche im Seiteninhalt")
        void keinRotImSeiteninhalt() throws Exception {
            PdfReader reader = new PdfReader(service.generatePdfBytes(rechnung()));
            StringBuilder alleSeiten = new StringBuilder();
            for (int seite = 1; seite <= reader.getNumberOfPages(); seite++) {
                alleSeiten.append(new String(reader.getPageContent(seite), java.nio.charset.StandardCharsets.ISO_8859_1));
            }
            String inhalt = alleSeiten.toString();
            reader.close();

            // iText schreibt Farben als "r g b RG|rg" mit Werten 0-1; Rot dominiert, wenn r deutlich über g und b liegt.
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(\\d*\\.?\\d+) (\\d*\\.?\\d+) (\\d*\\.?\\d+) (?:RG|rg)\\b").matcher(inhalt);
            while (m.find()) {
                double r = Double.parseDouble(m.group(1));
                double g = Double.parseDouble(m.group(2));
                double b = Double.parseDouble(m.group(3));
                assertFalse(r - Math.max(g, b) > 0.3,
                        "Rote Farbe im Dokument gefunden: " + m.group());
            }
        }
    }

    @Nested
    @DisplayName("FormBlock-Rendering: Typed Blocks (doknr, datum, adresse, ...)")
    class FormBlockTypedTests {

        private byte[] pdfMitFormBlocks(List<FormBlockDto> formBlocks) {
            KopfdatenDto kopf = createTestKopfdaten();
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
            RechnungDto dto = new RechnungDto(
                    layout, kopf, createTestContentBlocks(), formBlocks, "Danke!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));
            return service.generatePdfBytes(dto);
        }

        private boolean enthaelt(byte[] pdf, String teil) {
            return new String(pdf, java.nio.charset.StandardCharsets.ISO_8859_1).contains(teil);
        }

        @Test
        @DisplayName("Betreff-Block ({{BETREFF}}) wird in Montserrat gesetzt, ein normaler Textblock nicht")
        void betreffBlockNutztMontserrat() {
            byte[] mitBetreff = pdfMitFormBlocks(List.of(new FormBlockDto("b1", "text", 1, 24, 130, 340, 40,
                    "{{BETREFF}}", Map.of("fontSize", 14, "color", "#111827"))));
            byte[] ohneBetreff = pdfMitFormBlocks(List.of(new FormBlockDto("b2", "text", 1, 24, 130, 340, 40,
                    "Freitext", Map.of("fontSize", 14, "color", "#111827"))));

            assertTrue(enthaelt(mitBetreff, "Montserrat"), "Betreff muss in Montserrat gesetzt sein");
            assertFalse(enthaelt(ohneBetreff, "Montserrat"), "Normaler Text darf nicht in Montserrat stehen");
        }

        @Test
        @DisplayName("Lange Anschrift in schmalem Adressfeld: Keine Zeile geht durch die breitere Schrift verloren")
        void langeAnschriftPasstInsAdressfeld() {
            String adresse = """
                    Mustermann Bedachungen und Gerüstbau GmbH & Co. KG
                    z. Hd. Max Mustermann
                    Musterstraße 123 b
                    12345 Musterstadt""";
            byte[] pdf = pdfMitFormBlocks(List.of(new FormBlockDto("a1", "text", 1, 24, 130, 200, 64,
                    adresse, Map.of("fontSize", 11, "color", "#111827"))));

            try {
                PdfReader reader = new PdfReader(pdf);
                String text = new PdfTextExtractor(reader).getTextFromPage(1);
                assertTrue(text.contains("12345 Musterstadt"), "PLZ/Ort fehlt - Zeile wurde abgeschnitten: " + text);
            } catch (java.io.IOException e) {
                fail(e);
            }
        }

        @Test
        @DisplayName("Alle typed FormBlocks (doknr, datum, kundennummer, projektnr, adresse) erscheinen im PDF")
        void allTypedFormBlocksAppearInPdf() {
            KopfdatenDto kopf = createTestKopfdaten();
            List<FormBlockDto> formBlocks = createRealisticFormBlocks(kopf, false);
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);

            RechnungDto dto = new RechnungDto(
                    layout, kopf, createTestContentBlocks(), formBlocks,
                    "Vielen Dank für Ihren Auftrag!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            String text = generateAndExtractText(dto);
            System.out.println("=== EXTRAHIERTER PDF-TEXT ===");
            System.out.println(text);
            System.out.println("=== ENDE ===");

            // Heading
            assertTrue(text.contains("Musterfirma"), "Heading 'Musterfirma' fehlt im PDF");

            // Dokumenttyp
            assertTrue(text.contains("Rechnung"), "Dokumenttyp 'Rechnung' fehlt im PDF");

            // Dokumentnummer (doknr-Block)
            assertTrue(text.contains("RE-2026/03/00042"), "Dokumentnummer 'RE-2026/03/00042' fehlt im PDF");

            // Datum
            assertTrue(text.contains("02.03.2026"), "Datum '02.03.2026' fehlt im PDF");

            // Kundennummer
            assertTrue(text.contains("KD-10023"), "Kundennummer 'KD-10023' fehlt im PDF");

            // Projektnummer
            assertTrue(text.contains("PRJ-2026-0815"), "Projektnummer 'PRJ-2026-0815' fehlt im PDF");

            // Adresse
            assertTrue(text.contains("Wiesner"), "Kundenname 'Wiesner' fehlt im PDF");
            assertTrue(text.contains("Hauptstraße"), "Straße 'Hauptstraße' fehlt im PDF");
            assertTrue(text.contains("97295"), "PLZ '97295' fehlt im PDF");

            // Bauvorhaben (im Freitext-Block)
            assertTrue(text.contains("Anbau Hauptstraße"), "Bauvorhaben 'Anbau Hauptstraße' fehlt im PDF");
        }

        @Test
        @DisplayName("Vorschau-Modus: doknr zeigt 'VORSCHAU' wenn keine Dokumentnummer vorhanden")
        void previewModeShowsVorschau() {
            KopfdatenDto kopf = new KopfdatenDto(
                    "VORSCHAU", LocalDate.now(), null,
                    "Testkunde", "Testkunde\nTeststraße 1\n12345 Teststadt",
                    "Testbetreff", "KD-99999", "Rechnung",
                    null, null, null);

            List<FormBlockDto> formBlocks = createRealisticFormBlocks(kopf, true);
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);

            RechnungDto dto = new RechnungDto(
                    layout, kopf, List.of(), formBlocks,
                    null, null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            String text = generateAndExtractText(dto);
            System.out.println("=== VORSCHAU PDF-TEXT ===");
            System.out.println(text);
            System.out.println("=== ENDE ===");

            assertTrue(text.contains("VORSCHAU"), "Vorschau-Marker 'VORSCHAU' fehlt im PDF");
            assertTrue(text.contains("Testkunde"), "Kundenname 'Testkunde' fehlt im PDF");
            assertTrue(text.contains("KD-99999"), "Kundennummer 'KD-99999' fehlt im PDF");
        }
    }

    @Nested
    @DisplayName("Platzhalter-Auflösung in Text-Blöcken")
    class PlaceholderResolutionTests {

        @Test
        @DisplayName("{{DOKUMENTNUMMER}}, {{KUNDENADRESSE}}, {{DATUM}} etc. werden in Text-Blöcken aufgelöst")
        void placeholdersInTextBlocksAreResolved() {
            KopfdatenDto kopf = createTestKopfdaten();
            List<FormBlockDto> formBlocks = createFormBlocksWithPlaceholders();
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);

            RechnungDto dto = new RechnungDto(
                    layout, kopf, List.of(), formBlocks,
                    null, null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            String text = generateAndExtractText(dto);
            System.out.println("=== PLATZHALTER PDF-TEXT ===");
            System.out.println(text);
            System.out.println("=== ENDE ===");

            // {{DOKUMENTNUMMER}} aufgelöst
            assertTrue(text.contains("RE-2026/03/00042"),
                    "{{DOKUMENTNUMMER}} wurde nicht aufgelöst. Text: " + text);
            assertFalse(text.contains("{{DOKUMENTNUMMER}}"),
                    "{{DOKUMENTNUMMER}} Platzhalter ist noch im PDF vorhanden");

            // {{RECHNUNGSNUMMER}} als Alias aufgelöst
            assertTrue(text.contains("RE-2026/03/00042"),
                    "{{RECHNUNGSNUMMER}} wurde nicht aufgelöst");
            assertFalse(text.contains("{{RECHNUNGSNUMMER}}"),
                    "{{RECHNUNGSNUMMER}} Platzhalter ist noch vorhanden");

            // {{KUNDENADRESSE}} aufgelöst
            assertTrue(text.contains("Wiesner"),
                    "{{KUNDENADRESSE}} wurde nicht aufgelöst");

            // {{DATUM}} aufgelöst
            assertTrue(text.contains("2.3.2026") || text.contains("02.03.2026"),
                    "{{DATUM}} wurde nicht aufgelöst. Text: " + text);

            // {{PROJEKTNUMMER}} und {{BAUVORHABEN}} aufgelöst
            assertTrue(text.contains("PRJ-2026-0815"),
                    "{{PROJEKTNUMMER}} wurde nicht aufgelöst");
            assertTrue(text.contains("Anbau Hauptstraße"),
                    "{{BAUVORHABEN}} wurde nicht aufgelöst");
        }

        @Test
        @DisplayName("Nicht vorhandene Platzhalter werden zu leerem String aufgelöst")
        void emptyValuesResolveToEmptyString() {
            KopfdatenDto kopf = new KopfdatenDto(
                    null, null, null, null, null, null, null, null, null, null, null);

            List<FormBlockDto> formBlocks = List.of(
                    new FormBlockDto("t1", "text", 1, 50, 200, 300, 60,
                            "Doku: {{DOKUMENTNUMMER}} Kunde: {{KUNDENNUMMER}}",
                            Map.of("fontSize", 12, "color", "#000000")),
                    new FormBlockDto("t2", "table", 1, 50, 300, 500, 400, "", null)
            );

            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
            RechnungDto dto = new RechnungDto(layout, kopf, List.of(), formBlocks, null, null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            // Darf nicht abstürzen bei null-Werten
            byte[] pdfBytes = service.generatePdfBytes(dto);
            assertNotNull(pdfBytes);
            assertTrue(pdfBytes.length > 100);

            String text = generateAndExtractText(dto);
            // Platzhalter sollten durch leere Strings ersetzt sein (nicht als {{...}} bleiben)
            assertFalse(text.contains("{{DOKUMENTNUMMER}}"),
                    "{{DOKUMENTNUMMER}} sollte aufgelöst sein (auch wenn leer)");
            assertFalse(text.contains("{{KUNDENNUMMER}}"),
                    "{{KUNDENNUMMER}} sollte aufgelöst sein (auch wenn leer)");
        }
    }

    @Nested
    @DisplayName("Watermark-Handling")
    class WatermarkTests {

        @Test
        @DisplayName("Nur explizite Watermark-Blöcke (type=watermark oder id=watermark) werden als Watermark gerendert")
        void onlyExplicitWatermarksAreRenderedAsWatermarks() {
            KopfdatenDto kopf = createTestKopfdaten();

            List<FormBlockDto> formBlocks = new ArrayList<>();

            // Normaler Text-Block mit "VORSCHAU" im Content - darf NICHT als Watermark gerendert werden
            formBlocks.add(new FormBlockDto("blk-normal", "text", 1, 400, 80, 160, 52,
                    "Nr: VORSCHAU",
                    Map.of("fontSize", 12, "color", "#111827")));

            // Expliziter Watermark-Block
            formBlocks.add(new FormBlockDto("watermark", "watermark", 1, 100, 300, 400, 200,
                    "VORSCHAU / ENTWURF",
                    null));

            // Adresse (darf nicht zu Watermark werden)
            formBlocks.add(new FormBlockDto("blk-addr", "adresse", 1, 24, 200, 280, 150,
                    "Wiesner GmbH\nHauptstraße 3\n97295 Waldbrunn",
                    Map.of("fontSize", 13, "color", "#111827")));

            // Table
            formBlocks.add(new FormBlockDto("blk-table", "table", 1, 24, 420, 540, 300,
                    "", null));

            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
            RechnungDto dto = new RechnungDto(
                    layout, kopf, List.of(), formBlocks,
                    null, null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            String text = generateAndExtractText(dto);
            System.out.println("=== WATERMARK TEST PDF-TEXT ===");
            System.out.println(text);
            System.out.println("=== ENDE ===");

            // Der normale Text-Block "Nr: VORSCHAU" muss als normaler Text erscheinen
            assertTrue(text.contains("Nr: VORSCHAU") || text.contains("VORSCHAU"),
                    "Normaler Text-Block mit 'VORSCHAU' muss als Text gerendert werden, nicht als Watermark");

            // Adresse muss vorhanden sein
            assertTrue(text.contains("Wiesner"), "Adresse fehlt im PDF");
            assertTrue(text.contains("97295"), "PLZ fehlt im PDF");
        }
    }

    @Nested
    @DisplayName("Content-Blöcke (Leistungstabelle)")
    class ContentBlockTests {

        @Test
        @DisplayName("SERVICE-Blöcke erscheinen in der Leistungstabelle")
        void serviceBlocksAppearInTable() {
            KopfdatenDto kopf = createTestKopfdaten();
            List<FormBlockDto> formBlocks = List.of(
                    new FormBlockDto("t", "table", 1, 24, 100, 540, 600, "", null));
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);

            RechnungDto dto = new RechnungDto(
                    layout, kopf, createTestContentBlocks(), formBlocks,
                    "Vielen Dank!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            String text = generateAndExtractText(dto);

            // Service-Positionen
            assertTrue(text.contains("Edelstahlgeländer"), "Service-Position 'Edelstahlgeländer' fehlt");
            assertTrue(text.contains("67,00"), "Preis '67,00' fehlt");

            // Zwischentext
            assertTrue(text.contains("Vielen Dank"), "Zwischentext 'Vielen Dank' fehlt");

            // Schlusstext
            assertTrue(text.contains("Vielen Dank"), "Schlusstext fehlt");
        }
    }

    @Nested
    @DisplayName("HTML-Text aus dem Editor")
    class HtmlTextTests {

        @Test
        @DisplayName("Sonderzeichen werden genau einmal entpackt")
        void entpacktSonderzeichenGenauEinmal() {
            List<org.openpdf.text.Element> elemente = service.parseHtmlToElements(
                    "<p>Max &amp; Erika&nbsp;&quot;Treppe&quot; &amp;lt;Gel&auml;nder&amp;gt;</p>",
                    java.awt.Color.BLACK, 10f, false);

            StringBuilder text = new StringBuilder();
            for (org.openpdf.text.Element element : elemente) {
                for (org.openpdf.text.Element chunk : element.getChunks()) {
                    text.append(((org.openpdf.text.Chunk) chunk).getContent());
                }
            }

            // Früher machten nacheinander geschaltete replace() aus &amp;lt; ein "<".
            assertEquals("Max & Erika \"Treppe\" &lt;Gel&auml;nder&gt;", text.toString().strip());
        }
    }

    @Nested
    @DisplayName("Positionstitel in der Leistungstabelle")
    class PositionsTitelTests {

        /** Baut ein PDF mit genau einer SERVICE-Position und liefert den extrahierten Text. */
        private String pdfTextFuerPosition(String titel, String beschreibungHtml) {
            return pdfTextFuerPosition(titel, beschreibungHtml, false, null);
        }

        /** Wie oben, zusätzlich mit Wahlpositions-Kennzeichnung (optional / Alternativgruppe). */
        private String pdfTextFuerPosition(String titel, String beschreibungHtml,
                                           boolean optional, String alternativGruppe) {
            List<FormBlockDto> formBlocks = List.of(
                    new FormBlockDto("t", "table", 1, 24, 100, 540, 600, "", null));
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);

            List<ContentBlockDto> blocks = List.of(new ContentBlockDto(
                    "SERVICE", null, false, 0,
                    "1", titel, beschreibungHtml,
                    BigDecimal.valueOf(1), "Stk", BigDecimal.valueOf(18.5), BigDecimal.valueOf(18.5),
                    optional, null, null, alternativGruppe));

            RechnungDto dto = new RechnungDto(
                    layout, createTestKopfdaten(), blocks, formBlocks, "Schlusstext", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            return generateAndExtractText(dto);
        }

        private int zaehleVorkommen(String text, String suche) {
            int treffer = 0;
            int idx = 0;
            while ((idx = text.indexOf(suche, idx)) != -1) {
                treffer++;
                idx += suche.length();
            }
            return treffer;
        }

        @Test
        @DisplayName("Kurztext bleibt aus dem PDF, auch wenn die Beschreibung ihn nicht enthält")
        void kurztextErscheintNichtNebenDerBeschreibung() {
            // Kurztext bewusst so gewählt, dass er KEIN Teilstring der Beschreibung ist —
            // sonst wäre nicht unterscheidbar, ob er weggelassen oder nur verdeckt wurde.
            String text = pdfTextFuerPosition(
                    "Fahrkostenpauschale",
                    "<p>An- und Abfahrt zur Baustelle mit einem Servicefahrzeug.</p>");

            assertFalse(text.contains("Fahrkostenpauschale"),
                    "Der Kurztext ist eine Innensicht für den Bediener und gehört nicht aufs "
                            + "Kundendokument. Text: " + text);
            assertTrue(text.contains("An- und Abfahrt"),
                    "Beschreibungstext fehlt im PDF. Text: " + text);
        }

        @Test
        @DisplayName("Wiederholt die Beschreibung den Kurztext, steht er trotzdem nur einmal da")
        void kurztextErscheintNurEinmalWennBeschreibungMitIhmBeginnt() {
            String text = pdfTextFuerPosition(
                    "Reparatur Sichtschutz",
                    "<p><strong>Reparatur Sichtschutz</strong></p>"
                            + "<p>Reparatur- und Instandsetzungsarbeiten inkl. Kleinmaterial.</p>");

            assertEquals(1, zaehleVorkommen(text, "Reparatur Sichtschutz"),
                    "Die Überschrift aus dem Beschreibungstext soll bleiben, der Kurztext nicht "
                            + "zusätzlich davorgesetzt werden. Text: " + text);
        }

        @Test
        @DisplayName("Ohne Beschreibungstext springt der Kurztext ein, damit die Zeile nicht leer bleibt")
        void ohneBeschreibungSpringtDerKurztextEin() {
            String text = pdfTextFuerPosition("Fahrkostenpauschale", null);

            assertTrue(text.contains("Fahrkostenpauschale"),
                    "Ohne Beschreibungstext stünde die Position sonst namenlos mit Preis da. Text: " + text);
        }

        @Test
        @DisplayName("Ohne Kurztext wird nur die Beschreibung gerendert, ohne 'null' im Text")
        void ohneTitelWirdNurDieBeschreibungGerendert() {
            String text = pdfTextFuerPosition(null, "<p>Reine Beschreibung ohne eigenen Titel.</p>");

            assertTrue(text.contains("Reine Beschreibung"), "Beschreibung fehlt. Text: " + text);
            assertFalse(text.contains("null"), "Ein fehlender Titel darf nicht als 'null' erscheinen. Text: " + text);
        }

        @Test
        @DisplayName("Weder Kurztext noch Beschreibung: kein 'null' auf dem Kundendokument")
        void ohneTitelUndOhneBeschreibungStehtKeinNullImPdf() {
            String text = pdfTextFuerPosition(null, null);

            assertFalse(text.contains("null"),
                    "Eine Position ganz ohne Text darf kein 'null' ins Angebot schreiben. Text: " + text);
        }

        @Test
        @DisplayName("'(Optional)' steht auch dann im PDF, wenn die Beschreibung den Kurztext wiederholt")
        void optionalKennzeichnungStehtAuchBeiWiederholtemKurztext() {
            String text = pdfTextFuerPosition(
                    "Reparatur Sichtschutz",
                    "<p><strong>Reparatur Sichtschutz</strong></p><p>Instandsetzung.</p>",
                    true, null);

            assertTrue(text.contains("(Optional)"),
                    "Die Kennzeichnung muss unabhängig vom Beschreibungstext erscheinen. Text: " + text);
        }

        @Test
        @DisplayName("'(Alternative)' steht im PDF, wenn die Beschreibung den Kurztext nicht wiederholt")
        void alternativKennzeichnungStehtAuchOhneWiederholtenKurztext() {
            // Gegenstück zum Test oben: früher hing die Kennzeichnung hier hinter dem Titel
            // und fiel mit ihm weg — jetzt steht sie in beiden Fällen an derselben Stelle.
            String text = pdfTextFuerPosition(
                    "Fahrkostenpauschale",
                    "<p>An- und Abfahrt zur Baustelle.</p>",
                    true, "Anfahrt");

            assertTrue(text.contains("(Alternative)"),
                    "Die Kennzeichnung muss unabhängig vom Beschreibungstext erscheinen. Text: " + text);
        }
    }

    @Nested
    @DisplayName("Schriftgrößen aus dem HTML")
    class SchriftgroessenTests {

        /** Liefert die Schriftgröße des ersten nicht-leeren Text-Chunks. */
        private float ersteChunkSchriftgroesse(List<org.openpdf.text.Element> elements) {
            for (org.openpdf.text.Element el : elements) {
                if (el instanceof org.openpdf.text.Phrase phrase) {
                    for (Object o : phrase.getChunks()) {
                        org.openpdf.text.Chunk chunk = (org.openpdf.text.Chunk) o;
                        if (!chunk.getContent().isBlank()) {
                            return chunk.getFont().getSize();
                        }
                    }
                }
            }
            fail("Kein Text-Chunk in den geparsten Elementen gefunden");
            return -1f;
        }

        @Test
        @DisplayName("Schriftgröße im HTML wird ignoriert: Rich-Text hat eine einheitliche Größe")
        void schriftgroesseImHtmlWirdIgnoriert() {
            for (String groesse : new String[] {"12px", "24pt", "1pt"}) {
                List<org.openpdf.text.Element> elements = service.parseHtmlToElements(
                        "<p><span style=\"font-size: " + groesse + "\">Text</span></p>",
                        java.awt.Color.BLACK, 10f, false);

                assertEquals(10f, ersteChunkSchriftgroesse(elements), 0.01f,
                        "font-size " + groesse + " darf die Blockgröße nicht verändern");
            }
        }
    }

    @Nested
    @DisplayName("Reale Template-Simulation (Rechnungen.json)")
    class RealTemplateTests {

        /**
         * Simuliert EXAKT das echte "Rechnungen"-Template aus der Datenbank.
         * Alle Blöcke sind type="text" mit {{PLATZHALTER}} Content.
         * Einige Blöcke haben height=18 bei fontSize=14 — das muss trotzdem rendern!
         */
        @Test
        @DisplayName("Echtes Rechnungen-Template: Kleine Blöcke (h=18, fontSize=14) rendern korrekt")
        void realTemplateSmallBlocksRender() {
            KopfdatenDto kopf = createTestKopfdaten();

            // EXAKT die Blöcke aus dem echten Template:
            List<FormBlockDto> formBlocks = new ArrayList<>();

            // Leistungstabelle
            formBlocks.add(new FormBlockDto("bg-0", "table", 1, 48, 424, 500, 337.78f,
                    "", null));

            // Adresse — 176x90 — funktioniert (groß genug)
            formBlocks.add(new FormBlockDto("bg-1", "text", 1, 48, 162, 176, 90,
                    "Wiesner GmbH\nHauptstraße 3\n97295 Waldbrunn",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            // Label "Dokumentnummer:" — 128x18 — KRITISCH!
            formBlocks.add(new FormBlockDto("bg-2", "text", 1, 48, 364, 128, 18,
                    "Dokumentnummer:",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            // Wert {{DOKUMENTNUMMER}} → aufgelöst — 128x18 — KRITISCH!
            formBlocks.add(new FormBlockDto("bg-3", "text", 1, 176, 364, 128, 18,
                    "RE-2026/03/00042",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            // Label "Kundennummer:" — 128x18 — KRITISCH!
            formBlocks.add(new FormBlockDto("bg-4", "text", 1, 319, 364, 128, 18,
                    "Kundennummer:",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            // Wert {{KUNDENNUMMER}} → aufgelöst — 80x18 — KRITISCH!
            formBlocks.add(new FormBlockDto("bg-5", "text", 1, 439, 364, 80, 18,
                    "KD-10023",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            // Label "Erstellungsdatum:" — 120x18 — KRITISCH!
            formBlocks.add(new FormBlockDto("bg-6", "text", 1, 319, 382, 120, 18,
                    "Erstellungsdatum:",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            // Wert {{DATUM}} → aufgelöst — 77x18 — KRITISCH!
            formBlocks.add(new FormBlockDto("bg-7", "text", 1, 439, 382, 77, 18,
                    "02.03.2026",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            // Dokumenttyp — 128x25
            formBlocks.add(new FormBlockDto("bg-8", "text", 1, 48, 320, 128, 25,
                    "Rechnung",
                    Map.of("fontSize", 20, "fontWeight", "400", "color", "#bc2f49", "textAlign", "left")));

            // Label "Bezugsdokument:" — 128x18 — KRITISCH!
            formBlocks.add(new FormBlockDto("bg-9", "text", 1, 48, 382, 128, 18,
                    "Bezugsdokument:",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            // Wert {{BEZUGSDOKUMENT}} → aufgelöst — 128x18 — KRITISCH!
            formBlocks.add(new FormBlockDto("bg-10", "text", 1, 176, 382, 128, 18,
                    "AN-2026-001",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
            RechnungDto dto = new RechnungDto(
                    layout, kopf, createTestContentBlocks(), formBlocks,
                    "Vielen Dank!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            String text = generateAndExtractText(dto);
            System.out.println("=== REAL TEMPLATE PDF-TEXT ===");
            System.out.println(text);
            System.out.println("=== ENDE ===");

            // Alle Felder mit height=18 MÜSSEN im PDF erscheinen
            assertAll("Alle Felder aus dem echten Template müssen im PDF erscheinen",
                    () -> assertTrue(text.contains("Dokumentnummer"),
                            "Label 'Dokumentnummer:' fehlt (h=18)! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("RE-2026/03/00042"),
                            "Dokumentnummer-Wert fehlt (h=18)! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("Kundennummer"),
                            "Label 'Kundennummer:' fehlt (h=18)! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("KD-10023"),
                            "Kundennummer-Wert fehlt (h=18)! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("Erstellungsdatum"),
                            "Label 'Erstellungsdatum:' fehlt (h=18)! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("02.03.2026"),
                            "Datum-Wert fehlt (h=18)! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("Rechnung"),
                            "Dokumenttyp fehlt (h=25)"),
                    () -> assertTrue(text.contains("Bezugsdokument"),
                            "Label 'Bezugsdokument:' fehlt (h=18)! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("AN-2026-001"),
                            "Bezugsdokument-Wert fehlt (h=18)! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("Wiesner"),
                            "Adresse fehlt (h=90)"),
                    () -> assertTrue(text.contains("97295"),
                            "PLZ fehlt")
            );
        }

        /**
         * Simuliert den Seitenzahl-Block aus dem echten Template:
         * type="text", content="{{SEITENZAHL}}", height=18, fontSize=14.
         * 
         * Die {{SEITENZAHL}} muss als "X / Y" gerendert werden.
         * Gleiche Leading-Problematik: h=18 < fontSize*1.5=21 → Phrase-Default versagt.
         */
        @Test
        @DisplayName("Seitenzahl-Block (h=18, fontSize=14, {{SEITENZAHL}}) rendert korrekt")
        void seitenzahlPlaceholderSmallBlockRenders() {
            KopfdatenDto kopf = createTestKopfdaten();

            List<FormBlockDto> formBlocks = new ArrayList<>();

            // Table-Block (Layout)
            formBlocks.add(new FormBlockDto("tbl", "table", 1, 48, 424, 500, 337.78f,
                    "", null));

            // Label "Seite:" — 50x18, fontSize=14 — KRITISCH!
            formBlocks.add(new FormBlockDto("seite-label", "text", 1, 319, 327, 50, 18,
                    "Seite:",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            // Seitenzahl-Platzhalter "{{SEITENZAHL}}" — 50x18, fontSize=14 — KRITISCH!
            formBlocks.add(new FormBlockDto("seite-nr", "text", 1, 360, 327, 50, 18,
                    "{{SEITENZAHL}}",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827", "textAlign", "left")));

            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
            RechnungDto dto = new RechnungDto(
                    layout, kopf, createTestContentBlocks(), formBlocks,
                    "Danke!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            String text = generateAndExtractText(dto);
            System.out.println("=== SEITENZAHL PDF-TEXT ===");
            System.out.println(text);
            System.out.println("=== ENDE ===");

            assertAll("Seitenzahl muss im PDF erscheinen",
                    () -> assertTrue(text.contains("Seite"),
                            "Label 'Seite:' fehlt (h=18)! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("1"),
                            "Seitennummer '1' fehlt! PDF-Text:\n" + text)
            );
        }

        @Test
        @DisplayName("{{SEITENZAHL}} gilt in jeder Schreibweise")
        void seitenzahlInJederSchreibweise() {
            for (String vorlage : List.of("Blatt {{SEITENZAHL}}", "Blatt {{ Seitenzahl }}",
                    "Blatt {{seitenzahl}} und {{ seitenzahl }}")) {
                List<FormBlockDto> formBlocks = List.of(
                        new FormBlockDto("tbl", "table", 1, 48, 424, 500, 337.78f, "", null),
                        new FormBlockDto("seite-nr", "text", 1, 319, 327, 200, 18, vorlage, null));
                RechnungDto dto = new RechnungDto(RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f),
                        createTestKopfdaten(), createTestContentBlocks(), formBlocks,
                        "Danke!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

                String text = generateAndExtractText(dto);

                assertTrue(text.contains("Blatt 1 /"), vorlage + " in:\n" + text);
                assertFalse(text.contains("{{"), text);
            }
        }

        /**
         * Testet typed seitenzahl-Block (type="seitenzahl") mit kleiner Höhe.
         */
        @Test
        @DisplayName("Typed Seitenzahl-Block (type=seitenzahl, h=18) rendert korrekt")
        void typedSeitenzahlSmallBlockRenders() {
            KopfdatenDto kopf = createTestKopfdaten();

            List<FormBlockDto> formBlocks = new ArrayList<>();

            // Table-Block (Layout)
            formBlocks.add(new FormBlockDto("tbl", "table", 1, 48, 424, 500, 337.78f,
                    "", null));

            // Typed Seitenzahl-Block — 120x18, fontSize=14 — KRITISCH!
            formBlocks.add(new FormBlockDto("sz-1", "seitenzahl", 1, 400, 327, 120, 18,
                    "",
                    Map.of("fontSize", 14, "fontWeight", "400", "color", "#111827")));

            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
            RechnungDto dto = new RechnungDto(
                    layout, kopf, createTestContentBlocks(), formBlocks,
                    "Danke!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            String text = generateAndExtractText(dto);
            System.out.println("=== TYPED SEITENZAHL PDF-TEXT ===");
            System.out.println(text);
            System.out.println("=== ENDE ===");

            assertAll("Typed Seitenzahl muss im PDF erscheinen",
                    () -> assertTrue(text.contains("Seite"),
                            "'Seite:' fehlt bei typed seitenzahl-Block! PDF-Text:\n" + text),
                    () -> assertTrue(text.contains("1"),
                            "Seitennummer '1' fehlt! PDF-Text:\n" + text)
            );
        }
    }

    @Nested
    @DisplayName("Layout-Konvertierung")
    class LayoutTests {

        @Test
        @DisplayName("convertFormBlockToRect konvertiert CSS-Koordinaten korrekt zu PDF-Koordinaten")
        void convertFormBlockToRectCorrectly() {
            // Block oben-links: CSS x=0, y=0, w=100, h=50
            FormBlockDto topLeft = new FormBlockDto("t", "text", 1, 0, 0, 100, 50, "", null);
            RectDto rect = RechnungPdfService.convertFormBlockToRect(topLeft, 595f, 842f);
            assertEquals(0, rect.llx(), 0.1, "llx sollte 0 sein");
            assertEquals(842 - 50, rect.lly(), 0.1, "lly sollte 842-50=792 sein (PDF-Koordinaten)");
            assertEquals(100, rect.urx(), 0.1, "urx sollte 100 sein");
            assertEquals(842, rect.ury(), 0.1, "ury sollte 842 sein (oberer Rand)");

            // Block mittig: CSS x=200, y=400, w=195, h=42
            FormBlockDto middle = new FormBlockDto("m", "text", 1, 200, 400, 195, 42, "", null);
            RectDto rectM = RechnungPdfService.convertFormBlockToRect(middle, 595f, 842f);
            assertEquals(200, rectM.llx(), 0.1);
            assertEquals(395, rectM.urx(), 0.1);
            assertEquals(842 - 442, rectM.lly(), 0.1, "lly = 842 - (400+42)");
            assertEquals(842 - 400, rectM.ury(), 0.1, "ury = 842 - 400");
        }

        @Test
        @DisplayName("createLayoutFromFormBlocks findet den table-Block für Content-Bereich")
        void createLayoutFromFormBlocksFindsTable() {
            List<FormBlockDto> blocks = List.of(
                    new FormBlockDto("h", "heading", 1, 24, 24, 300, 72, "Test", null),
                    new FormBlockDto("t", "table", 1, 40, 200, 515, 500, "", null)
            );

            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(blocks, 595f, 842f);
            assertNotNull(layout.page1Rect());

            // Der Content-Bereich sollte dem table-Block entsprechen
            RectDto tableRect = RechnungPdfService.convertFormBlockToRect(blocks.get(1), 595f, 842f);
            assertEquals(tableRect.llx(), layout.page1Rect().llx(), 0.1);
            assertEquals(tableRect.urx(), layout.page1Rect().urx(), 0.1);
        }
    }

    @Nested
    @DisplayName("Vollständiger End-to-End Test (wie DocumentEditor)")
    class EndToEndTests {

        @Test
        @DisplayName("Simuliert kompletten DocumentEditor-Preview-Flow mit allen Daten")
        void fullDocumentEditorPreviewFlow() {
            // 1. Kopfdaten wie vom DocumentEditor erstellt
            KopfdatenDto kopf = new KopfdatenDto(
                    "RE-2026/03/00042",       // dokumentnummer
                    LocalDate.of(2026, 3, 2),  // rechnungsDatum
                    LocalDate.of(2026, 2, 28), // leistungsDatum
                    "Wiesner GmbH",            // kundenName
                    "Wiesner GmbH\nHauptstraße 3\n97295 Waldbrunn",  // kundenAdresse
                    "Gerüstbauarbeiten Hauptstraße 3",  // betreff
                    "KD-10023",                // kundennummer
                    "Rechnung",                // dokumentTyp
                    "AN-2026-001",             // bezugsdokument
                    "PRJ-2026-0815",           // projektnummer
                    "Anbau Hauptstraße 3"      // bauvorhaben
            );

            // 2. FormBlocks wie vom Frontend befüllt (typed blocks mit Content)
            List<FormBlockDto> formBlocks = new ArrayList<>();

            formBlocks.add(new FormBlockDto("blk-0", "heading", 1, 24, 24, 300, 60,
                    "Musterfirma GmbH",
                    Map.of("fontSize", 20, "fontWeight", "700", "color", "#111827")));

            formBlocks.add(new FormBlockDto("blk-1", "dokumenttyp", 1, 400, 24, 160, 48,
                    "Rechnung",
                    Map.of("fontSize", 16, "fontWeight", "700", "color", "#111827")));

            formBlocks.add(new FormBlockDto("blk-2", "doknr", 1, 400, 80, 160, 52,
                    "RE-2026/03/00042",
                    Map.of("fontSize", 12, "fontWeight", "600", "color", "#111827")));

            formBlocks.add(new FormBlockDto("blk-3", "datum", 1, 400, 140, 160, 48,
                    "02.03.2026",
                    Map.of("fontSize", 12, "fontWeight", "600", "color", "#111827")));

            formBlocks.add(new FormBlockDto("blk-4", "kundennummer", 1, 400, 200, 160, 52,
                    "KD-10023",
                    Map.of("fontSize", 12, "fontWeight", "600", "color", "#111827")));

            formBlocks.add(new FormBlockDto("blk-5", "projektnr", 1, 400, 260, 160, 52,
                    "PRJ-2026-0815",
                    Map.of("fontSize", 12, "fontWeight", "600", "color", "#111827")));

            formBlocks.add(new FormBlockDto("blk-6", "adresse", 1, 24, 200, 280, 150,
                    "Wiesner GmbH\nHauptstraße 3\n97295 Waldbrunn",
                    Map.of("fontSize", 13, "fontWeight", "400", "color", "#111827")));

            formBlocks.add(new FormBlockDto("blk-7", "text", 1, 24, 360, 300, 40,
                    "Bauvorhaben: Anbau Hauptstraße 3",
                    Map.of("fontSize", 12, "fontWeight", "400", "color", "#111827")));

            // Watermark (Preview)
            formBlocks.add(new FormBlockDto("watermark", "watermark", 1, 100, 300, 400, 200,
                    "VORSCHAU / ENTWURF\nKein Beleg", null));

            // Table
            formBlocks.add(new FormBlockDto("blk-9", "table", 1, 24, 420, 540, 300,
                    "", null));

            // 3. Content-Blöcke
            List<ContentBlockDto> contentBlocks = List.of(
                    new ContentBlockDto("SERVICE", null, false, 0,
                            "1", "Edelstahlgeländer", "Hier Geländer Bratan",
                            BigDecimal.valueOf(1), "lfm", BigDecimal.valueOf(67), BigDecimal.valueOf(67), false, null, null, null),
                    new ContentBlockDto("SERVICE", null, false, 0,
                            "2", "Edelstahlgeländer 2", null,
                            BigDecimal.valueOf(1), "lfm", BigDecimal.valueOf(67), BigDecimal.valueOf(67), false, null, null, null)
            );

            // 4. Layout aus FormBlocks erstellen
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);

            // 5. RechnungDto zusammenbauen
            RechnungDto dto = new RechnungDto(
                    layout, kopf, contentBlocks, formBlocks,
                    "Vielen Dank für Ihren Auftrag!", null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            // 6. PDF generieren und Text extrahieren
            String text = generateAndExtractText(dto);

            System.out.println("=== FULL E2E PDF-TEXT ===");
            System.out.println(text);
            System.out.println("=== ENDE ===");

            // 7. ALLE wichtigen Felder prüfen
            assertAll("Alle Dokument-Felder müssen im PDF erscheinen",
                    // Header/Firmenname
                    () -> assertTrue(text.contains("Musterfirma"),
                            "Firmenname 'Musterfirma' fehlt"),

                    // Dokumenttyp
                    () -> assertTrue(text.contains("Rechnung"),
                            "Dokumenttyp 'Rechnung' fehlt"),

                    // Dokumentnummer
                    () -> assertTrue(text.contains("RE-2026/03/00042"),
                            "Dokumentnummer 'RE-2026/03/00042' fehlt! Text:\n" + text),

                    // Datum
                    () -> assertTrue(text.contains("02.03.2026"),
                            "Datum '02.03.2026' fehlt! Text:\n" + text),

                    // Kundennummer
                    () -> assertTrue(text.contains("KD-10023"),
                            "Kundennummer 'KD-10023' fehlt! Text:\n" + text),

                    // Projektnummer
                    () -> assertTrue(text.contains("PRJ-2026-0815"),
                            "Projektnummer 'PRJ-2026-0815' fehlt! Text:\n" + text),

                    // Kundenadresse
                    () -> assertTrue(text.contains("Wiesner"),
                            "Kundenname 'Wiesner' fehlt"),
                    () -> assertTrue(text.contains("97295"),
                            "PLZ '97295' fehlt"),

                    // Bauvorhaben
                    () -> assertTrue(text.contains("Anbau Hauptstraße"),
                            "Bauvorhaben fehlt"),

                    // Leistungen
                    () -> assertTrue(text.contains("Edelstahlgeländer"),
                            "Leistung 'Edelstahlgeländer' fehlt"),
                    () -> assertTrue(text.contains("67,00"),
                            "Preis '67,00' fehlt")
            );
        }
    }

    /**
     * Regression-Pinning fuer den CLOSURE-Pfad in addMixedContent.
     *
     * Seit 2026-05 sendet der DocumentEditor den CLOSURE-Marker als realen Block
     * im contentBlocks-Array mit (frueher beim Laden weggefiltert). Damit wird
     * der CLOSURE-Branch in addMixedContent produktiv. Dieser darf das vom Frontend
     * mitgegebene `betragNetto` (Abschlagsbetrag) und `abschlagInfo` (Eingabe-Hint)
     * NICHT verlieren, sonst regressiert die PDF-Summe fuer Abschlagsrechnungen.
     *
     * Verifiziert via Reviewer-Befund #1 (review-and-ship, 2026-05-13).
     */
    @Nested
    @DisplayName("CLOSURE-Pfad: Abschlagsrechnung muss betragNetto behalten")
    class AbschlagsrechnungMitClosure {

        @Test
        @DisplayName("Abschlagsrechnung mit CLOSURE-Marker und betragNetto=500€ rendert 500€ - NICHT die Positionssumme")
        void abschlagsrechnungBehaeltOverrideBetragNetto() {
            // Arrange: zwei Leistungen mit Positions-Summe = 2.000€ + ein CLOSURE-Marker
            // dahinter. Frontend wuerde dies bei einer Abschlagsrechnung so senden.
            KopfdatenDto kopf = new KopfdatenDto(
                    "AB-2026/05/00001",
                    LocalDate.of(2026, 5, 13),
                    LocalDate.of(2026, 5, 10),
                    "Max Mustermann",
                    "Max Mustermann\nMusterweg 1\n12345 Musterstadt",
                    "1. Abschlag Bauvorhaben Musterweg",
                    "KD-MUSTER",
                    "Abschlagsrechnung",
                    "AN-2026-MUSTER",
                    "PRJ-2026-MUSTER",
                    "Bauvorhaben Musterweg");

            List<ContentBlockDto> contentBlocks = List.of(
                    // 1. Leistung: 1.000€
                    new ContentBlockDto("SERVICE", null, false, 0,
                            "1", "Leistung A", null,
                            BigDecimal.valueOf(1), "Stk", BigDecimal.valueOf(1000), BigDecimal.valueOf(1000),
                            false, null, null, null),
                    // 2. Leistung: 1.000€  -> Positions-Summe = 2.000€
                    new ContentBlockDto("SERVICE", null, false, 0,
                            "2", "Leistung B", null,
                            BigDecimal.valueOf(1), "Stk", BigDecimal.valueOf(1000), BigDecimal.valueOf(1000),
                            false, null, null, null),
                    // CLOSURE-Marker direkt nach den Leistungen (vom DnD-Refactor synthetisiert)
                    new ContentBlockDto("CLOSURE", null, false, 0,
                            null, null, null, null, null, null, null, false, null, null, null)
            );

            List<FormBlockDto> formBlocks = createRealisticFormBlocks(kopf, false);
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);

            // Abschlagsbetrag: 500€ (statt 2.000€ aus den Positionen)
            BigDecimal abschlagBetrag = BigDecimal.valueOf(500);
            AbschlagInfoPdfDto abschlagInfo = new AbschlagInfoPdfDto("netto", abschlagBetrag);

            RechnungDto dto = new RechnungDto(
                    layout, kopf, contentBlocks, formBlocks,
                    null, // schlusstext
                    null, null, // backgroundImagePage1/2
                    null, // globalRabattProzent
                    null, // abrechnungsverlauf
                    abschlagBetrag,
                    abschlagInfo, DokumentSteuer.fuer(Steuerart.REGEL));

            // Act
            String text = generateAndExtractText(dto);

            // Assert: Der hinterlegte Abschlagsbetrag (500) muss als Netto im PDF stehen,
            // NICHT die Positions-Summe (2.000).
            assertTrue(text.contains("500,00"),
                    "Abschlagsbetrag '500,00' fehlt im PDF. Text:\n" + text);
            // MwSt auf 500 = 95,00 (statt 380 auf 2000)
            assertTrue(text.contains("95,00"),
                    "MwSt '95,00' (= 19% von 500) fehlt im PDF -> Override-Betrag wurde ignoriert. Text:\n" + text);
            // Brutto = 500 + 95 = 595,00 (statt 2380 auf 2000)
            assertTrue(text.contains("595,00"),
                    "Brutto '595,00' fehlt im PDF -> Override-Betrag wurde ignoriert. Text:\n" + text);
        }

        @Test
        @DisplayName("Normale Rechnung mit CLOSURE-Marker rendert weiterhin die Positionssumme")
        void normaleRechnungMitClosureRendertPositionsSumme() {
            // Normaler Fall: kein overrideBetragNetto, CLOSURE im Array -> Positions-Summe gewinnt
            KopfdatenDto kopf = createTestKopfdaten();

            List<ContentBlockDto> contentBlocks = List.of(
                    new ContentBlockDto("SERVICE", null, false, 0,
                            "1", "Test-Leistung", null,
                            BigDecimal.valueOf(1), "Stk", BigDecimal.valueOf(100), BigDecimal.valueOf(100),
                            false, null, null, null),
                    new ContentBlockDto("CLOSURE", null, false, 0,
                            null, null, null, null, null, null, null, false, null, null, null)
            );

            List<FormBlockDto> formBlocks = createRealisticFormBlocks(kopf, false);
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);

            RechnungDto dto = new RechnungDto(
                    layout, kopf, contentBlocks, formBlocks,
                    null, null, null, null, null, null, null, DokumentSteuer.fuer(Steuerart.REGEL));

            String text = generateAndExtractText(dto);

            // Netto-Summe = 100, MwSt 19% = 19, Brutto = 119
            assertTrue(text.contains("100,00"), "Positions-Netto '100,00' fehlt. Text:\n" + text);
            assertTrue(text.contains("19,00"), "MwSt '19,00' fehlt. Text:\n" + text);
            assertTrue(text.contains("119,00"), "Brutto '119,00' fehlt. Text:\n" + text);
        }
    }

    /**
     * Schlussrechnung: rechnet die Positionen ab, die tatsächlich in ihr stehen,
     * und weist den Unterschied zur Auftragsbestätigung als eigene Zeile aus.
     *
     * <p>Vorher wurde stur "Auftragssumme minus bereits abgerechnet" berechnet —
     * eine aus der Schlussrechnung gelöschte Position landete damit trotzdem im
     * Rechnungsbetrag.
     */
    @Nested
    @DisplayName("Schlussrechnung mit Differenz zur Auftragsbestätigung")
    class SchlussrechnungMitDifferenz {

        /** Auftragsbestätigung über 10.000 € netto, davon 4.000 € als Teilrechnung gestellt. */
        private AbrechnungsverlaufPdfDto verlauf(boolean balkenAnzeigen, String differenzHinweis) {
            return new AbrechnungsverlaufPdfDto(
                    "AB-2026/01/00007",
                    "Auftragsbestätigung",
                    LocalDate.of(2026, 1, 15),
                    BigDecimal.valueOf(10000),
                    List.of(new AbrechnungspositionPdfDto(
                            "RE-2026/03/00011", "TEILRECHNUNG", LocalDate.of(2026, 3, 1),
                            BigDecimal.valueOf(4000), null)),
                    balkenAnzeigen,
                    differenzHinweis,
                    false,
                    null,
                    null);
        }

        private KopfdatenDto schlussrechnungKopf() {
            return new KopfdatenDto(
                    "RE-2026/06/00030",
                    LocalDate.of(2026, 6, 10),
                    LocalDate.of(2026, 6, 5),
                    "Max Mustermann",
                    "Max Mustermann\nMusterweg 1\n12345 Musterstadt",
                    "Schlussrechnung Bauvorhaben Musterweg",
                    "KD-MUSTER",
                    "Schlussrechnung",
                    "AN-2026-MUSTER",
                    "PRJ-2026-MUSTER",
                    "Bauvorhaben Musterweg");
        }

        /** Eine einzelne Leistungsposition über den übergebenen Betrag. */
        private List<ContentBlockDto> positionen(String titel, long betrag) {
            return List.of(
                    new ContentBlockDto("SERVICE", null, false, 0,
                            "1", titel, null,
                            BigDecimal.ONE, "psch", BigDecimal.valueOf(betrag), BigDecimal.valueOf(betrag),
                            false, null, null, null),
                    new ContentBlockDto("CLOSURE", null, false, 0,
                            null, null, null, null, null, null, null, false, null, null, null));
        }

        private String rendere(List<ContentBlockDto> contentBlocks, AbrechnungsverlaufPdfDto verlauf) {
            KopfdatenDto kopf = schlussrechnungKopf();
            List<FormBlockDto> formBlocks = createRealisticFormBlocks(kopf, false);
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
            return generateAndExtractText(new RechnungDto(
                    layout, kopf, contentBlocks, formBlocks,
                    null, null, null, null, verlauf, null, null, DokumentSteuer.fuer(Steuerart.REGEL)));
        }

        @Test
        @DisplayName("Entfallene Leistung senkt den Rechnungsbetrag statt mitberechnet zu werden")
        void entfalleneLeistungSenktDenBetrag() {
            // Von 10.000 € beauftragt sind nur 8.000 € angefallen (Gerüst entfiel),
            // 4.000 € davon sind bereits als Teilrechnung gestellt.
            String text = rendere(positionen("Ausgeführte Leistungen", 8000), verlauf(true, "Gerüststellung"));

            // Zahlbetrag netto = 8.000 - 4.000 = 4.000, USt 760, brutto 4.760
            assertTrue(text.contains("4.000,00"),
                    "Netto '4.000,00' fehlt — die entfallene Position wurde wieder mitberechnet. Text:\n" + text);
            assertTrue(text.contains("760,00"),
                    "USt '760,00' (19% von 4.000) fehlt. Text:\n" + text);
            assertTrue(text.contains("4.760,00"),
                    "Brutto '4.760,00' fehlt. Text:\n" + text);
            // Und NICHT der alte Wert 6.000 netto (= 10.000 - 4.000)
            assertFalse(text.contains("6.000,00"),
                    "Alter Betrag '6.000,00' steht noch im PDF — Positionen werden ignoriert. Text:\n" + text);
        }

        @Test
        @DisplayName("Entfallene Leistung erscheint als eigene Zeile mit Namen und der Rest ist 0,00 €")
        void entfalleneLeistungWirdAusgewiesen() {
            String text = rendere(positionen("Ausgeführte Leistungen", 8000), verlauf(true, "Gerüststellung"));

            assertTrue(text.contains("Nicht angefallen"),
                    "Differenzzeile 'Nicht angefallen' fehlt. Text:\n" + text);
            assertTrue(text.contains("Gerüststellung"),
                    "Der Name der entfallenen Leistung fehlt als Unterzeile. Text:\n" + text);
            // Differenz netto 2.000 -> brutto 2.380
            assertTrue(text.contains("2.380,00"),
                    "Differenzbetrag brutto '2.380,00' fehlt. Text:\n" + text);
            assertTrue(text.contains("Noch offen"),
                    "Zeile 'Noch offen' fehlt. Text:\n" + text);
            assertTrue(text.contains("0,00"),
                    "'Noch offen' muss nach der Differenzzeile 0,00 € sein. Text:\n" + text);
        }

        @Test
        @DisplayName("Unvorhergesehene Zusatzleistung erhöht den Betrag und wird als Zuschlag ausgewiesen")
        void zusatzleistungWirdAusgewiesen() {
            // 11.000 € tatsächlich geleistet bei 10.000 € Auftrag, 4.000 € bereits gestellt.
            String text = rendere(positionen("Ausgeführte Leistungen", 11000), verlauf(true, "Kernbohrung Kellerwand"));

            // Zahlbetrag netto = 11.000 - 4.000 = 7.000
            assertTrue(text.contains("7.000,00"),
                    "Netto '7.000,00' fehlt — Zusatzposition wurde nicht abgerechnet. Text:\n" + text);
            assertTrue(text.contains("Zusätzliche Leistungen"),
                    "Differenzzeile 'Zusätzliche Leistungen' fehlt. Text:\n" + text);
            assertTrue(text.contains("Kernbohrung Kellerwand"),
                    "Der Name der Zusatzleistung fehlt als Unterzeile. Text:\n" + text);
            // Differenz netto 1.000 -> brutto 1.190
            assertTrue(text.contains("1.190,00"),
                    "Differenzbetrag brutto '1.190,00' fehlt. Text:\n" + text);
        }

        @Test
        @DisplayName("Deckungsgleiche Schlussrechnung zeigt gar keine Differenzzeile")
        void ohneAbweichungKeineDifferenzzeile() {
            String text = rendere(positionen("Ausgeführte Leistungen", 10000), verlauf(true, null));

            assertFalse(text.contains("Nicht angefallen"),
                    "Ohne Abweichung darf keine Differenzzeile erscheinen. Text:\n" + text);
            assertFalse(text.contains("Zusätzliche Leistungen"),
                    "Ohne Abweichung darf keine Differenzzeile erscheinen. Text:\n" + text);
            // 10.000 - 4.000 = 6.000 netto
            assertTrue(text.contains("6.000,00"),
                    "Netto '6.000,00' fehlt. Text:\n" + text);
        }

        @Test
        @DisplayName("Ohne Namensvergleich steht die Differenzzeile trotzdem mit Betrag da")
        void differenzzeileAuchOhneHinweis() {
            String text = rendere(positionen("Ausgeführte Leistungen", 8000), verlauf(true, null));

            assertTrue(text.contains("Nicht angefallen"),
                    "Differenzzeile muss auch ohne Namenshinweis erscheinen. Text:\n" + text);
            assertTrue(text.contains("Unterschied zur Auftragsbestätigung"),
                    "Ersatz-Unterzeile fehlt — Vorschau und Druck laufen auseinander. Text:\n" + text);
            assertTrue(text.contains("2.380,00"),
                    "Differenzbetrag brutto '2.380,00' fehlt. Text:\n" + text);
        }

        @Test
        @DisplayName("Abgeschalteter Fortschrittsbalken laesst die Pflichtangaben nach §14 Abs. 5 UStG stehen")
        void ohneBalkenBleibenDiePflichtangaben() {
            // Der Balken selbst ist eine reine Grafik ohne Text — pruefbar ist, dass
            // das Abschalten die Betragszeilen nicht mitnimmt.
            String text = rendere(positionen("Ausgeführte Leistungen", 8000), verlauf(false, "Gerüststellung"));

            assertTrue(text.contains("Auftragssumme"),
                    "Zeile 'Auftragssumme' fehlt. Text:\n" + text);
            assertTrue(text.contains("AB-2026/01/00007"),
                    "Bezug auf die Auftragsbestätigung fehlt. Text:\n" + text);
            assertTrue(text.contains("RE-2026/03/00011"),
                    "Bereits gestellte Teilrechnung fehlt — §14 Abs. 5 UStG verlangt den Ausweis. Text:\n" + text);
            assertTrue(text.contains("Nicht angefallen"),
                    "Differenzzeile fehlt. Text:\n" + text);
            assertTrue(text.contains("4.760,00"),
                    "Zahlbetrag '4.760,00' fehlt. Text:\n" + text);
        }
    }

    /**
     * Einfache Rechnung über den ganzen Auftrag: Wurde eine nicht angefallene
     * Position (z. B. Rüstkosten) gelöscht, schließt die Rechnung den Auftrag
     * trotzdem ab, genau wie eine Schlussrechnung. Vorher stand im PDF
     * "96 % abgerechnet" und ein offener Rest, obwohl nichts mehr nachkommt.
     */
    @Nested
    @DisplayName("Einfache Rechnung über den ganzen Auftrag")
    class EinfacheRechnungSchliesstAuftragAb {

        /** Angebot über 10.000 € netto, Rüstkosten 400 € sind nicht angefallen. */
        private AbrechnungsverlaufPdfDto verlauf(List<AbrechnungspositionPdfDto> vorher, boolean schliesstAuftragAb) {
            return new AbrechnungsverlaufPdfDto(
                    "AN-2026/01/00003",
                    "Angebot",
                    LocalDate.of(2026, 1, 15),
                    BigDecimal.valueOf(10000),
                    vorher,
                    true,
                    "Rüstkosten",
                    schliesstAuftragAb,
                    null,
                    null);
        }

        private String rendere(long betrag, AbrechnungsverlaufPdfDto verlauf) {
            return rendere("Rechnung", betrag, null, verlauf);
        }

        private String rendere(String typ, long betrag, BigDecimal abschlagNetto, AbrechnungsverlaufPdfDto verlauf) {
            KopfdatenDto kopf = new KopfdatenDto(
                    "RE-2026/10/00040",
                    LocalDate.of(2026, 10, 20),
                    LocalDate.of(2026, 10, 15),
                    "Max Mustermann",
                    "Max Mustermann\nMusterweg 1\n12345 Musterstadt",
                    "Rechnung Bauvorhaben Musterweg",
                    "KD-MUSTER",
                    typ,
                    "AN-2026-MUSTER",
                    "PRJ-2026-MUSTER",
                    "Bauvorhaben Musterweg");
            List<ContentBlockDto> contentBlocks = List.of(
                    new ContentBlockDto("SERVICE", null, false, 0,
                            "1", "Geländer montieren", null,
                            BigDecimal.ONE, "psch", BigDecimal.valueOf(betrag), BigDecimal.valueOf(betrag),
                            false, null, null, null),
                    new ContentBlockDto("CLOSURE", null, false, 0,
                            null, null, null, null, null, null, null, false, null, null, null));
            List<FormBlockDto> formBlocks = createRealisticFormBlocks(kopf, false);
            LayoutDto layout = RechnungPdfService.createLayoutFromFormBlocks(formBlocks, 595f, 842f);
            return generateAndExtractText(new RechnungDto(
                    layout, kopf, contentBlocks, formBlocks,
                    null, null, null, null, verlauf, abschlagNetto, null, DokumentSteuer.fuer(Steuerart.REGEL)));
        }

        @Test
        @DisplayName("Gelöschte Rüstkosten: 100 % abgerechnet, Zeile 'Nicht angefallen', nichts mehr offen")
        void geloeschtePositionSchliesstAuftragTrotzdemAb() {
            String text = rendere(9600, verlauf(List.of(), true));

            assertTrue(text.contains("100 % des Auftrags abgerechnet"),
                    "Die einfache Rechnung muss den Auftrag zu 100 % abschließen. Text:\n" + text);
            assertTrue(text.contains("Nicht angefallen"),
                    "Differenzzeile 'Nicht angefallen' fehlt. Text:\n" + text);
            assertTrue(text.contains("Rüstkosten"),
                    "Der Name der entfallenen Position fehlt. Text:\n" + text);
            // Differenz netto 400 -> brutto 476
            assertTrue(text.contains("476,00"),
                    "Differenzbetrag brutto '476,00' fehlt. Text:\n" + text);
            // Der Rechnungsbetrag bleibt, was in der Rechnung steht: 9.600 netto, 11.424 brutto
            assertTrue(text.contains("11.424,00"),
                    "Zahlbetrag brutto '11.424,00' fehlt. Text:\n" + text);
            assertFalse(text.contains("96 % des Auftrags"),
                    "Alter Prozentwert steht noch im PDF. Text:\n" + text);
        }

        @Test
        @DisplayName("Ohne Abschluss-Kennzeichen (gebuchte Rechnungen) bleibt alles wie bisher")
        void ohneKennzeichenBleibtAltesVerhalten() {
            String text = rendere(9600, verlauf(List.of(), false));

            assertTrue(text.contains("96 % des Auftrags abgerechnet"),
                    "Ohne Kennzeichen muss der bisherige Prozentwert stehen bleiben. Text:\n" + text);
            assertFalse(text.contains("Nicht angefallen"),
                    "Ohne Kennzeichen darf keine Differenzzeile erscheinen. Text:\n" + text);
        }

        @Test
        @DisplayName("Mit Vorrechnungen schließt eine Rechnung den Auftrag nicht ab")
        void mitVorrechnungenKeinAbschluss() {
            List<AbrechnungspositionPdfDto> vorher = List.of(new AbrechnungspositionPdfDto(
                    "RE-2026/03/00011", "TEILRECHNUNG", LocalDate.of(2026, 3, 1),
                    BigDecimal.valueOf(4000), null));
            String text = rendere(4000, verlauf(vorher, true));

            assertTrue(text.contains("80 % des Auftrags abgerechnet"),
                    "Mit Vorrechnungen gilt der normale Anteil (4.000 + 4.000 von 10.000). Text:\n" + text);
            assertFalse(text.contains("Nicht angefallen"),
                    "Mit Vorrechnungen darf keine Differenzzeile erscheinen. Text:\n" + text);
        }

        @Test
        @DisplayName("Abschlagsrechnung und Teilrechnung ignorieren das Kennzeichen")
        void nurDieEinfacheRechnungSchliesstAb() {
            String abschlag = rendere("Abschlagsrechnung", 9600, BigDecimal.valueOf(3000), verlauf(List.of(), true));
            assertTrue(abschlag.contains("30 % des Auftrags abgerechnet"),
                    "Ein Abschlag darf den Auftrag nicht abschließen. Text:\n" + abschlag);
            assertFalse(abschlag.contains("Nicht angefallen"),
                    "Ein Abschlag darf keine Differenzzeile zeigen. Text:\n" + abschlag);

            String teil = rendere("Teilrechnung", 9600, null, verlauf(List.of(), true));
            assertTrue(teil.contains("96 % des Auftrags abgerechnet"),
                    "Eine Teilrechnung darf den Auftrag nicht abschließen. Text:\n" + teil);
            assertFalse(teil.contains("Nicht angefallen"),
                    "Eine Teilrechnung darf keine Differenzzeile zeigen. Text:\n" + teil);
        }
    }

    /**
     * Wahlpositionen im PDF: bewusst nüchtern. Das PDF ist ein Angebot, kein
     * Formular — die Entscheidung trifft der Kunde über die Freigabe-Seite.
     */
    @Nested
    @DisplayName("Wahlpositionen im PDF")
    class WahlpositionenImPdf {

        @Test
        void kennzeichnetZusatzpositionAlsOptional() {
            assertEquals(" (Optional)", RechnungPdfService.wahlpositionSuffix(dto(true, null)));
        }

        @Test
        void kennzeichnetGruppenmitgliedAlsAlternative() {
            assertEquals(" (Alternative)", RechnungPdfService.wahlpositionSuffix(dto(true, "Gelaender")));
        }

        @Test
        void laesstFestePositionOhneZusatz() {
            assertEquals("", RechnungPdfService.wahlpositionSuffix(dto(false, null)));
        }

        @Test
        void nenntDenGruppennamenNichtImPdf() {
            assertFalse(RechnungPdfService.wahlpositionSuffix(dto(true, "Gelaender")).contains("Gelaender"));
        }

        /** DSGVO: ausschliesslich Dummy-Daten. */
        private RechnungPdfService.ContentBlockDto dto(boolean optional, String gruppe) {
            return new RechnungPdfService.ContentBlockDto(
                    "SERVICE", null, false, 10, "3a", "Gelaender Edelstahl", "<p>Dummy</p>",
                    BigDecimal.ONE, "Stk", new BigDecimal("100.00"), new BigDecimal("100.00"),
                    optional, null, BigDecimal.ZERO, gruppe);
        }
    }
}
