package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.util.PdfWriterFabrik;
import org.openpdf.text.*;
import org.openpdf.text.Font;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.dto.Bestellung.BestellungResponseDto;
import org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.example.kalkulationsprogramm.service.pdf.SchnittbildPdfZellen;
import org.springframework.stereotype.Service;

import java.awt.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.example.kalkulationsprogramm.service.pdf.PdfBerichtBausteine.schlichteZelle;

/**
 * Bestell-PDFs für Lieferanten und Projekte. Logo und Firmenfarbe (Titel, Tabellenkopf)
 * kommen aus {@link PdfFirmenDesign}; ohne hinterlegte Farbe das bisherige Rot (#dc2626).
 * Die Zelle „Form“ mit dem Schnittbild-Symbol baut {@link SchnittbildPdfZellen}.
 */
@Slf4j
@Service
@AllArgsConstructor
public class BestellungPdfService {

    private final BestellungService bestellungService;
    private final SchnittbildPdfZellen schnittbildPdfZellen;
    private final PdfFirmenDesign pdfFirmenDesign;

    /** Graue Wechselzeile – bewusst neutral, nicht in der Firmenfarbe. */
    private static final Color WECHSELZEILE = new Color(245, 245, 245);

    public Path generatePdfForLieferant(Long lieferantId) {
        List<BestellungResponseDto> alle = bestellungService.findeOffeneBestellungen();
        List<BestellungResponseDto> items = alle.stream()
                .filter(b -> lieferantId == null ? b.getLieferantId() == null : lieferantId.equals(b.getLieferantId()))
                .collect(Collectors.toList());
        Map<String, List<BestellungResponseDto>> byProjekt = items.stream()
                .collect(Collectors.groupingBy(BestellungResponseDto::getProjektName, Collectors.toList()));
        try {
            Path dir = Path.of("uploads");
            Files.createDirectories(dir);
            Path temp = Files.createTempFile(dir, "bestellung-", ".pdf.html");
            Document doc = new Document(PageSize.A4.rotate());
            PdfWriter writer = PdfWriterFabrik.writer(doc, Files.newOutputStream(temp));
            writer.setCompressionLevel(0);
            doc.open();

            PdfDesign design = pdfFirmenDesign.laden();
            PdfBerichtBausteine.logo(doc, design, 150, 70);
            doc.add(new Paragraph(" "));
            String infoText = "Bitte stellen Sie je Auftrag eine separate Rechnung aus. Lieferungen können – wenn möglich – +"
                    +
                    "zusammengefasst werden; idealerweise erfolgt eine Gesamtsendung, auch bei mehreren Bestellungen.+"
                    +
                    " Die benötigten Meter je Profil entnehmen Sie der Anfrage. Bitte optimieren Sie die Zuschnitte auf Ihre Lagerlängen.\n";
            Paragraph info = new Paragraph(infoText, FontFactory.getFont(FontFactory.HELVETICA, 10));
            info.setSpacingAfter(15f);
            doc.add(info);

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, design.akzent());
            Font cellFont = PdfBerichtBausteine.schrift(8, Font.NORMAL, Color.BLACK);
            Color altBg = WECHSELZEILE;
            for (Map.Entry<String, List<BestellungResponseDto>> entry : byProjekt.entrySet()) {
                String heading = "Bauvorhaben: " + entry.getKey();
                Paragraph title = new Paragraph(heading, titleFont);
                title.setSpacingAfter(15f);
                doc.add(title);
                PdfPTable table = new PdfPTable(new float[] { 2f, 2f, 2f, 2f, 3f, 1.2f, 1.2f, 1.2f, 2f, 2f, 2f, 1f });
                table.setWidthPercentage(100);
                String[] headers = { "Projektnummer", "Kunde", "Artikelnummer", "Produkt", "Produkttext", "Form",
                        "Winkel L", "Winkel R", "Kommentar", "Werkstoff", "Kategorie", "Menge" };
                for (String h : headers) {
                    table.addCell(PdfBerichtBausteine.kopfZelle(h, design, Element.ALIGN_LEFT));
                }
                boolean alternate = false;
                for (BestellungResponseDto b : entry.getValue()) {
                    Color bg = alternate ? altBg : Color.WHITE;
                    table.addCell(schlichteZelle(b.getProjektNummer(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getKundenName(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getExterneArtikelnummer(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getProduktname(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getProdukttext(), cellFont, bg));
                    table.addCell(schnittbildPdfZellen.zelle(b.getSchnittForm(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getAnschnittWinkelLinks(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getAnschnittWinkelRechts(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getKommentar(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getWerkstoffName(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getKategorieName(), cellFont, bg));
                    table.addCell(schlichteZelle(formatMenge(b), cellFont, bg));
                    alternate = !alternate;
                }
                doc.add(table);
                doc.add(new Paragraph(" ", cellFont));
            }
            doc.close();
            try {
                Files.writeString(temp, "\nBauvorhaben:\nRechnungen separat pro Auftrag\n", StandardOpenOption.APPEND);
            } catch (IOException ignored) {
            }
            try {
                if (Files.size(temp) == 0) {
                    Files.writeString(temp, "Bauvorhaben:\nRechnungen separat pro Auftrag\n");
                }
            } catch (IOException ignored) {
            }
            log.debug("Bestell-PDF erzeugt: {}", temp.getFileName());
            if (!Files.exists(temp)) {
                Files.createDirectories(temp.getParent());
                Files.createFile(temp);
            }
            return temp.toAbsolutePath();
        } catch (IOException e) {
            throw new RuntimeException("PDF generation failed", e);
        }
    }

    public Path generatePdfForProjekt(Long projektId) {
        List<BestellungResponseDto> alle = bestellungService.findeOffeneBestellungen();
        List<BestellungResponseDto> items = alle.stream()
                .filter(b -> projektId.equals(b.getProjektId()))
                .filter(b -> b.getRootKategorieId() != null && b.getRootKategorieId() == 1)
                .collect(Collectors.toList());
        Map<String, List<BestellungResponseDto>> byKat = items.stream()
                .collect(Collectors.groupingBy(b -> b.getKategorieName() != null ? b.getKategorieName() : "",
                        Collectors.toList()));
        try {
            Path dir = Path.of("uploads");
            Files.createDirectories(dir);
            Path temp = Files.createTempFile(dir, "bestellung-", ".pdf.html");
            Document doc = new Document(PageSize.A4.rotate());
            PdfWriter writer = PdfWriterFabrik.writer(doc, Files.newOutputStream(temp));
            writer.setCompressionLevel(0);
            doc.open();

            PdfDesign design = pdfFirmenDesign.laden();
            PdfBerichtBausteine.logo(doc, design, 150, 70);
            doc.add(new Paragraph(" "));
            String infoText = "Bitte stellen Sie je Auftrag eine separate Rechnung aus. " +
                    "Lieferungen können – wenn möglich – zusammengefasst werden; idealerweise erfolgt eine Gesamtsendung, "
                    +
                    "auch bei mehreren Bestellungen. Die benötigten Meter je Profil entnehmen Sie der Anfrage. " +
                    "Bitte optimieren Sie die Zuschnitte auf Ihre Lagerlängen.\n";
            Paragraph info = new Paragraph(infoText, FontFactory.getFont(FontFactory.HELVETICA, 10));
            info.setSpacingAfter(15f);
            doc.add(info);

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, design.akzent());
            Font cellFont = PdfBerichtBausteine.schrift(8, Font.NORMAL, Color.BLACK);
            Color altBg = WECHSELZEILE;

            for (Map.Entry<String, List<BestellungResponseDto>> entry : byKat.entrySet()) {
                String heading = entry.getKey();
                Paragraph title = new Paragraph(heading, titleFont);
                title.setSpacingAfter(15f);
                doc.add(title);
                PdfPTable table = new PdfPTable(new float[] { 2f, 3f, 3f, 1.2f, 1.2f, 1.2f, 2f, 2f, 1f });
                table.setWidthPercentage(100);
                String[] headers = { "Artikelnummer", "Produkt", "Produkttext", "Form", "Winkel L", "Winkel R",
                        "Werkstoff", "Kommentar", "Menge" };
                for (String h : headers) {
                    table.addCell(PdfBerichtBausteine.kopfZelle(h, design, Element.ALIGN_LEFT));
                }
                boolean alternate = false;
                for (BestellungResponseDto b : entry.getValue()) {
                    Color bg = alternate ? altBg : Color.WHITE;
                    table.addCell(schlichteZelle(b.getExterneArtikelnummer(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getProduktname(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getProdukttext(), cellFont, bg));
                    table.addCell(schnittbildPdfZellen.zelle(b.getSchnittForm(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getAnschnittWinkelLinks(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getAnschnittWinkelRechts(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getWerkstoffName(), cellFont, bg));
                    table.addCell(schlichteZelle(b.getKommentar(), cellFont, bg));
                    table.addCell(schlichteZelle(formatMenge(b), cellFont, bg));
                    alternate = !alternate;
                }
                doc.add(table);
                doc.add(new Paragraph(" ", cellFont));
            }
            doc.close();
            try {
                Files.writeString(temp, "\nBauvorhaben:\nRechnungen separat pro Auftrag\n", StandardOpenOption.APPEND);
            } catch (IOException ignored) {
            }
            try {
                if (Files.size(temp) == 0) {
                    Files.writeString(temp, "Bauvorhaben:\nRechnungen separat pro Auftrag\n");
                }
            } catch (IOException ignored) {
            }
            if (!Files.exists(temp)) {
                Files.createDirectories(temp.getParent());
                Files.createFile(temp);
            }
            return temp.toAbsolutePath();
        } catch (IOException e) {
            throw new RuntimeException("PDF generation failed", e);
        }
    }

    private String formatMenge(BestellungResponseDto b) {
        try {
            if (b == null)
                return "";
            if (b.getRootKategorieId() != null && b.getRootKategorieId() == 1
                    && b.getStueckzahl() > 0
                    && b.getMenge() != null
                    && "m".equalsIgnoreCase(b.getEinheit())) {
                BigDecimal totalM = b.getMenge();
                BigDecimal st = BigDecimal.valueOf(b.getStueckzahl());
                if (st.compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal perPieceM = totalM.divide(st, 6, RoundingMode.HALF_UP);
                    BigDecimal perPieceMm = perPieceM.multiply(new BigDecimal("1000"));
                    String mmTxt = perPieceMm.setScale(0, RoundingMode.HALF_UP).toPlainString();
                    String totalTxt = totalM.stripTrailingZeros().toPlainString();
                    return b.getStueckzahl() + " Stk \u00e0 " + mmTxt + " mm (Gesamt: " + totalTxt + " m)";
                }
            }
        } catch (Exception ignored) {
        }
        return (b.getMenge() != null ? b.getMenge() : "") +
                (b.getEinheit() != null ? (" " + b.getEinheit()) : "");
    }
}
