package org.example.kalkulationsprogramm.controller;

import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentImportService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.example.kalkulationsprogramm.service.MobileObjectAccessService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Manueller Dokument-Importer beim Lieferanten (PC und Handy-Scan): Schritt 1 Auslesen,
 * Schritt 2 Speichern. Prüft Lieferant und Scan-Rechte der Handy-App; die Arbeit macht
 * {@link LieferantDokumentImportService}.
 */
@RestController
@RequestMapping("/api/lieferanten")
@RequiredArgsConstructor
public class LieferantDokumentImportController {

    private static final Logger log = LoggerFactory.getLogger(LieferantDokumentImportController.class);

    private final LieferantenRepository lieferantenRepository;
    private final LieferantDokumentService dokumentService;
    private final LieferantDokumentImportService importService;

    /**
     * Analysiert ein Dokument und gibt die extrahierten Metadaten zurück (Schritt 1: Upload &amp;
     * Analyse). Das Dokument wird nur temporär analysiert, NICHT gespeichert. Bei Sammel-PDFs
     * (z. B. Amazon) kommen alle erkannten Rechnungen zurück.
     */
    @PostMapping(value = "/{id}/dokumente/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<LieferantDokumentDto.MultiInvoiceAnalyzeResponse>> analyzeDokument(
            @PathVariable Long id,
            @RequestPart("datei") MultipartFile datei) {
        if (!lieferantenRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        try {
            var mobile = MobilePrincipal.current();
            if (mobile != null && dokumentService.getBerechtigungen(mobile.mitarbeiterId()).getScanbarTypen().isEmpty()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
            if (mobile != null && !MobileObjectAccessService.istErlaubterMobilScan(datei)) {
                return ResponseEntity.badRequest().build();
            }
            return ResponseEntity.ok(importService.analysiere(datei));
        } catch (Exception e) {
            // Nur die Fehlerart: Die Meldung kann Pfad und Originalnamen vom Gerät enthalten (DSGVO).
            log.warn("Analyse des Lieferanten-Dokuments fehlgeschlagen: {}", e.getClass().getSimpleName());
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Importiert ein Dokument mit den vom Benutzer bearbeiteten Metadaten (Schritt 2: Speichern).
     * Gibt es die Dokumentnummer beim Lieferanten schon, wird die Datei nur ergänzt, wenn sie zum
     * vorhandenen Beleg gehört (PDF oder XML kommt später), sonst 409.
     */
    @PostMapping(value = "/{id}/dokumente/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<?> importDokument(
            @PathVariable Long id,
            @RequestPart("datei") MultipartFile datei,
            @RequestPart("metadata") LieferantDokumentDto.ImportRequest request,
            @RequestParam(value = "token", required = false) String token) {
        Lieferanten lieferant = lieferantenRepository.findById(id).orElse(null);
        if (lieferant == null) {
            return ResponseEntity.notFound().build();
        }

        var mobile = MobilePrincipal.current();
        var typ = request.getDokumentTyp() != null ? request.getDokumentTyp() : LieferantDokumentTyp.RECHNUNG;
        if (mobile != null && !dokumentService.getBerechtigungen(mobile.mitarbeiterId()).getScanbarTypen().contains(typ)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (mobile != null && !MobileObjectAccessService.istErlaubterMobilScan(datei)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Bitte ein Foto oder PDF hochladen."));
        }
        // Duplikat-Prüfung: je Lieferant und Dokumentart gibt es jede Nummer nur einmal
        if (importService.nummerVergeben(id, request.getDokumentNummer(), typ, request.getBetragBrutto())) {
            var ergaenzt = importService.ergaenzeVorhandenenBeleg(id, request.getDokumentNummer(), typ, datei,
                    mobile != null);
            if (ergaenzt.isPresent()) {
                return ResponseEntity.ok(dokumentService.getDokumentById(ergaenzt.get().getId()));
            }
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "Ein Dokument mit der Nummer '" +
                            request.getDokumentNummer() + "' existiert bereits für diesen Lieferanten."));
        }

        var dokument = importService.importiere(lieferant, typ, datei, request, token);
        try {
            return ResponseEntity.ok(dokumentService.getDokumentById(dokument.getId()));
        } catch (Exception e) {
            // Wie beim Speichern: nur die Fehlerart loggen und mit 500 zurückrollen.
            log.warn("Import des Lieferanten-Dokuments fehlgeschlagen: {}", e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
