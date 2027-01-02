package org.example.kalkulationsprogramm.controller;

import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.DokumentDateiPruefung;
import org.example.kalkulationsprogramm.service.ImportAngabenPruefung;
import org.example.kalkulationsprogramm.service.LieferantDokumentImportService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Manueller Dokument-Importer beim Lieferanten am PC: Schritt 1 Auslesen, Schritt 2 Speichern. Die Arbeit macht
 * {@link LieferantDokumentImportService}. Das Handy kommt hier nicht hin ({@code MobileApiPolicy}), es scannt über
 * {@link ScanController}.
 */
@RestController
@RequestMapping("/api/lieferanten")
@RequiredArgsConstructor
public class LieferantDokumentImportController {

    private static final Logger log = LoggerFactory.getLogger(LieferantDokumentImportController.class);

    private final LieferantenRepository lieferantenRepository;
    private final LieferantDokumentService dokumentService;
    private final LieferantDokumentImportService importService;
    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;

    /**
     * Analysiert ein Dokument und gibt die extrahierten Metadaten zurück (Schritt 1: Upload &amp;
     * Analyse). Das Dokument wird nur temporär analysiert, NICHT gespeichert. Bei Sammel-PDFs
     * (z. B. Amazon) kommen alle erkannten Rechnungen zurück. Ließ sich nichts lesen, kommt ein leerer
     * Eintrag mit {@code analyseQuelle = "KEINE"}. Erlaubt sind PDF, XML, JPG und PNG, sonst 400.
     */
    @PostMapping(value = "/{id}/dokumente/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<LieferantDokumentDto.MultiInvoiceAnalyzeResponse>> analyzeDokument(
            @PathVariable Long id,
            @RequestPart("datei") MultipartFile datei) {
        if (!lieferantenRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        try {
            return ResponseEntity.ok(importService.analysiere(datei));
        } catch (UngueltigeEingabeException e) {
            throw e;
        } catch (Exception e) {
            // Nur die Fehlerart: Die Meldung kann Pfad und Originalnamen vom Gerät enthalten (DSGVO).
            log.warn("Analyse des Lieferanten-Dokuments fehlgeschlagen: {}", e.getClass().getSimpleName());
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Importiert ein Dokument mit den vom Benutzer bearbeiteten Metadaten (Schritt 2: Speichern).
     * Gibt es die Dokumentnummer beim Lieferanten schon, wird die Datei nur ergänzt, wenn sie zum
     * vorhandenen Beleg gehört (PDF oder XML kommt später), sonst 409. Das neue Dokument gilt als von Hand
     * geprüft: Kein späteres Auslesen ändert seine Angaben. Wer hochlädt, steht am Dokument.
     */
    @PostMapping(value = "/{id}/dokumente/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<?> importDokument(
            @PathVariable Long id,
            @RequestPart("datei") MultipartFile datei,
            @RequestPart("metadata") LieferantDokumentDto.ImportRequest request,
            Authentication auth) {
        Lieferanten lieferant = lieferantenRepository.findById(id).orElse(null);
        if (lieferant == null) {
            return ResponseEntity.notFound().build();
        }

        DokumentDateiPruefung.pruefe(datei);
        ImportAngabenPruefung.pruefe(request);
        var typ = request.getDokumentTyp() != null ? request.getDokumentTyp() : LieferantDokumentTyp.RECHNUNG;
        // Je Lieferant und Dokumentart gibt es jede Nummer nur einmal, außer bei geänderten Angeboten und ABs
        if (importService.nummerVergeben(id, typ, request)) {
            var ergaenzt = importService.ergaenzeVorhandenenBeleg(id, request.getDokumentNummer(), typ, datei);
            if (ergaenzt.isPresent()) {
                return ResponseEntity.ok(dokumentService.getDokumentById(ergaenzt.get().getId()));
            }
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "Ein Dokument mit der Nummer '" +
                            request.getDokumentNummer() + "' existiert bereits für diesen Lieferanten."));
        }

        var dokument = importService.importiere(lieferant, typ, datei, request,
                angemeldeterMitarbeiter.handelnderMitarbeiter(auth).orElse(null));
        try {
            return ResponseEntity.ok(dokumentService.getDokumentById(dokument.getId()));
        } catch (Exception e) {
            // Wie beim Speichern: nur die Fehlerart loggen und mit 500 zurückrollen.
            log.warn("Import des Lieferanten-Dokuments fehlgeschlagen: {}", e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
