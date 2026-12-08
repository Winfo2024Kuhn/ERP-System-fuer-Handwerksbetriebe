package org.example.kalkulationsprogramm.controller;

import java.net.MalformedURLException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.ProjektAuswertungPdfService;
import org.example.kalkulationsprogramm.service.zeitbuchung.ProjektZeitauswertung;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Zeit-Auswertung eines Projekts nach Arbeitsgängen, als JSON ({@link ProjektZeitauswertung}) und als
 * PDF (Regiebericht, {@link ProjektAuswertungPdfService}). Aus dem früheren
 * {@code ZeitverwaltungController} ausgelagert (Issue #451); Pfade und Antworten unverändert.
 */
@RestController
@RequestMapping("/api/zeitverwaltung")
@RequiredArgsConstructor
public class ProjektZeitauswertungController {

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final ProjektAuswertungPdfService projektAuswertungPdfService;

    /** Projektauswertung als PDF (Regiebericht, inline). */
    @GetMapping("/auswertung/projekt/{projektId}/pdf")
    public ResponseEntity<Resource> getProjektAuswertungPdf(
            @PathVariable Long projektId,
            @RequestParam(required = false) LocalDate von,
            @RequestParam(required = false) LocalDate bis,
            @RequestParam(required = false) Long mitarbeiterId,
            @RequestParam(required = false, defaultValue = "datum") String sortField,
            @RequestParam(required = false, defaultValue = "asc") String sortDir,
            @RequestParam(required = false, defaultValue = "arbeitsgang") String groupBy) {
        Path pdfPath = projektAuswertungPdfService.generatePdf(projektId, von, bis, mitarbeiterId, sortField, sortDir,
                groupBy);
        try {
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"Regiebericht.pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(new UrlResource(pdfPath.toUri()));
        } catch (MalformedURLException e) {
            throw new RuntimeException("Error loading PDF", e);
        }
    }

    /** Projektauswertung gruppiert nach Tätigkeiten/Arbeitsgängen, absteigend nach Stunden. */
    @GetMapping("/auswertung/projekt/{projektId}")
    public ResponseEntity<Map<String, Object>> getProjektAuswertung(
            @PathVariable Long projektId,
            @RequestParam(required = false) LocalDate von,
            @RequestParam(required = false) LocalDate bis,
            @RequestParam(required = false) Long mitarbeiterId) {
        return ResponseEntity.ok(ProjektZeitauswertung.auswerten(
                projektId, zeitbuchungRepository.findByProjektId(projektId), von, bis, mitarbeiterId));
    }
}
