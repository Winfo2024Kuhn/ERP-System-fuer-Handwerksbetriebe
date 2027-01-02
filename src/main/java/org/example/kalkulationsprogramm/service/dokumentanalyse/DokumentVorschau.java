package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.AnalyzeResponse;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.MultiInvoiceAnalyzeResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Liest eine hochgeladene Datei aus, ohne etwas zu speichern, und teilt PDFs mit mehreren Rechnungen auf. */
@Slf4j
@Service
@RequiredArgsConstructor
public class DokumentVorschau {

    private final AnalyseDateiZugriff dateiZugriff;
    private final ERechnungDatenLeser eRechnungLeser;
    private final DokumentKiAufruf kiAufruf;
    private final KiVorschauLeser vorschauLeser;
    private final ObjectMapper objectMapper;

    /**
     * Analysiert eine Datei OHNE sie als Dokument zu speichern.
     * Wird für den manuellen Dokument-Importer verwendet (Vorschau der extrahierten
     * Daten).
     * 
     * @param dateiPfad        Pfad zur temporären Datei
     * @param originalFilename Original-Dateiname für MIME-Type Erkennung
     * @return AnalyzeResponse DTO mit extrahierten Daten
     */
    public AnalyzeResponse analyzeFile(Path dateiPfad, String originalFilename) {
        try {
            dateiPfad = dateiZugriff.validiereAnalyseDateiPfad(dateiPfad, true);
            String lower = originalFilename.toLowerCase();

            // 1. Versuche ZUGFeRD-Extraktion bei PDF
            if (lower.endsWith(".pdf")) {
                var zugferdResult = eRechnungLeser.versucheZugferdExtraktionFuerPreview(dateiPfad, originalFilename);
                if (zugferdResult != null) {
                    return zugferdResult;
                }
            }

            // 2. Versuche XML-Extraktion bei XML-Dateien
            if (lower.endsWith(".xml")) {
                var xmlResult = eRechnungLeser.versucheXmlExtraktionFuerPreview(
                        dateiZugriff.leseXmlDateiSicher(dateiPfad, true));
                if (xmlResult != null) {
                    return xmlResult;
                }
            }

            // 3. Fallback: KI-Analyse (für PDFs und Bilder)
            return analysierePerKiFuerPreview(dateiPfad, originalFilename);

        } catch (Exception e) {
            // Nur die Fehlerart: Datei-Fehler nennen Serverpfad und Dateinamen.
            log.error("Fehler bei Dateianalyse: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * Analysiert eine PDF auf MEHRERE Rechnungen (z.B. Amazon mit 2+ Rechnungen).
     * Erkennt "Seite x/y" Muster um Grenzen zu identifizieren und splittet die PDF.
     * 
     * @param dateiPfad        Pfad zur PDF-Datei
     * @param originalFilename Original-Dateiname
     * @return Liste von MultiInvoiceAnalyzeResponse (bei einzelner Rechnung: Liste
     *         mit 1 Element)
     */
    public List<MultiInvoiceAnalyzeResponse> analyzeFileForMultipleInvoices(
            Path dateiPfad, String originalFilename) {

        List<MultiInvoiceAnalyzeResponse> results = new ArrayList<>();

        try {
            dateiPfad = dateiZugriff.validiereAnalyseDateiPfad(dateiPfad, true);

            // Nur PDFs können mehrere Rechnungen enthalten
            if (!originalFilename.toLowerCase().endsWith(".pdf")) {
                // Für nicht-PDFs: Normale Analyse
                var singleResult = analyzeFile(dateiPfad, originalFilename);
                if (singleResult != null) {
                    results.add(alsErgebnis("alle", singleResult, null));
                }
                return results;
            }

            // KI fragen: Wie viele Dokumente sind in dieser PDF?
            byte[] pdfBytes = Files.readAllBytes(dateiPfad);
            String multiDocPrompt = DokumentAnalysePrompts.MEHRERE_DOKUMENTE;
            String jsonResponse = kiAufruf.rufKiMitPrompt(pdfBytes, "application/pdf", multiDocPrompt);

            if (jsonResponse == null) {
                // Fallback: Einzelne Analyse
                var singleResult = analyzeFile(dateiPfad, originalFilename);
                if (singleResult != null) {
                    results.add(alsErgebnis("alle", singleResult, pdfBytes));
                }
                return results;
            }

            // JSON parsen
            var jsonArray = objectMapper.readTree(jsonResponse);

            if (!jsonArray.isArray() || jsonArray.size() == 0) {
                // Fallback: Einzelne Analyse
                var singleResult = analyzeFile(dateiPfad, originalFilename);
                if (singleResult != null) {
                    results.add(alsErgebnis("alle", singleResult, pdfBytes));
                }
                return results;
            }

            // Mehrere Rechnungen erkannt - PDF splitten
            try (PDDocument originalDoc = Loader.loadPDF(dateiPfad.toFile())) {

                int totalPages = originalDoc.getNumberOfPages();

                for (var invoiceNode : jsonArray) {
                    String pageRange = invoiceNode.has("seiten") ? invoiceNode.get("seiten").asString("") : "alle";

                    // Parse AnalyzeResponse von diesem Invoice-Node
                    var analyzeResponse = vorschauLeser.parseJsonToAnalyzeResponse(invoiceNode.toString());

                    // PDF-Seiten extrahieren
                    int[] pages = parsePageRange(pageRange, totalPages);
                    byte[] splitPdfBytes = extractPages(originalDoc, pages);

                    results.add(alsErgebnis(pageRange, analyzeResponse, splitPdfBytes));
                }
            }
            // Eine einzelne ZUGFeRD-Rechnung: Das Konto aus der eingebetteten XML ist genau, die KI kann sich verlesen.
            if (results.size() == 1 && results.getFirst().getAnalyzeResponse() != null) {
                var ausXml = eRechnungLeser.versucheZugferdExtraktionFuerPreview(dateiPfad, originalFilename);
                if (ausXml != null && ausXml.getBankkonto() != null) {
                    results.getFirst().getAnalyzeResponse().setBankkonto(ausXml.getBankkonto());
                }
            }

            return results;

        } catch (Exception e) {
            log.error("Fehler bei Multi-Invoice-Analyse: {}", e.getClass().getSimpleName());
            // Fallback: Einzelne Analyse
            try {
                var singleResult = analyzeFile(dateiPfad, originalFilename);
                if (singleResult != null) {
                    byte[] pdfBytes = Files.readAllBytes(dateiPfad);
                    results.add(alsErgebnis("alle", singleResult, pdfBytes));
                }
            } catch (Exception ex) {
                log.error("Auch Fallback fehlgeschlagen: {}", ex.getClass().getSimpleName());
            }
            return results;
        }
    }

    /**
     * KI-Analyse die ein DTO zurückgibt (für Preview).
     */
    AnalyzeResponse analysierePerKiFuerPreview(Path dateiPfad, String originalFilename) {
        try {
            byte[] bytes = Files.readAllBytes(dateiPfad);
            String mimeType = AnalyseDateiZugriff.mimeTyp(originalFilename);

            String jsonResponse = kiAufruf.rufDokumentAnalyse(bytes, mimeType, false, false);
            if (jsonResponse == null) {
                return null;
            }

            // JSON parsen und DTO erstellen
            return vorschauLeser.parseJsonToAnalyzeResponse(jsonResponse);

        } catch (Exception e) {
            // Nur die Fehlerart: Lesefehler nennen Serverpfad und Dateinamen.
            log.error("KI-Preview fehlgeschlagen: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    private int[] parsePageRange(String pageRange, int totalPages) {
        if (pageRange == null || pageRange.equalsIgnoreCase("alle")) {
            int[] all = new int[totalPages];
            for (int i = 0; i < totalPages; i++) {
                all[i] = i;
            }
            return all;
        }

        try {
            List<Integer> pages = new ArrayList<>();
            String[] parts = pageRange.split(",");
            for (String part : parts) {
                part = part.trim();
                if (part.contains("-")) {
                    String[] range = part.split("-");
                    int start = Integer.parseInt(range[0].trim()) - 1; // 0-indexed
                    int end = Integer.parseInt(range[1].trim()) - 1;
                    for (int i = start; i <= end && i < totalPages; i++) {
                        if (i >= 0)
                            pages.add(i);
                    }
                } else {
                    int page = Integer.parseInt(part) - 1;
                    if (page >= 0 && page < totalPages)
                        pages.add(page);
                }
            }
            return pages.stream().mapToInt(Integer::intValue).toArray();
        } catch (Exception e) {
            log.warn("Konnte Page-Range nicht parsen: {}", pageRange);
            int[] all = new int[totalPages];
            for (int i = 0; i < totalPages; i++) {
                all[i] = i;
            }
            return all;
        }
    }

    private byte[] extractPages(PDDocument sourceDoc, int[] pageIndices) throws Exception {
        try (PDDocument newDoc = new PDDocument()) {
            for (int pageIndex : pageIndices) {
                if (pageIndex >= 0 && pageIndex < sourceDoc.getNumberOfPages()) {
                    newDoc.addPage(sourceDoc.getPage(pageIndex));
                }
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            newDoc.save(baos);
            return baos.toByteArray();
        }
    }

    /** @param teilPdf Seiten dieses Belegs; {@code null}, wenn es keine eigene PDF gibt */
    private static MultiInvoiceAnalyzeResponse alsErgebnis(String pageRange, AnalyzeResponse daten, byte[] teilPdf) {
        return MultiInvoiceAnalyzeResponse.builder()
                .pageRange(pageRange)
                .analyzeResponse(daten)
                .splitPdfBase64(teilPdf == null ? null : Base64.getEncoder().encodeToString(teilPdf))
                .build();
    }
}
