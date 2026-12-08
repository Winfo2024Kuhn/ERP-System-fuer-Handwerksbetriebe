package org.example.kalkulationsprogramm.controller;

import java.util.Map;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.AutoMahnVersandService;
import org.example.kalkulationsprogramm.service.dokumentstand.DokumentStandService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * PDF-Endpunkte der Ausgangsdokumente: exportiertes PDF ablegen (samt Stand festhalten),
 * alter Rückfall-Endpunkt für gespeicherte PDFs und die Mahn-Vorschau. Aus dem
 * {@link AusgangsGeschaeftsDokumentController} ausgelagert (Issue #438); Pfade, Rechte und
 * Antworten sind unverändert.
 */
@RestController
@RequestMapping("/api/ausgangs-dokumente")
@RequiredArgsConstructor
public class AusgangsDokumentPdfController {

    private static final Logger log = LoggerFactory.getLogger(AusgangsDokumentPdfController.class);

    private final AusgangsGeschaeftsDokumentService service;
    private final AutoMahnVersandService autoMahnVersandService;
    private final DokumentStandService standService;

    /**
     * Reine Vorschau: rendert die Mahn-PDF einer beliebigen Stufe ohne irgendetwas
     * zu persistieren oder zu versenden. Wird vom DokumentUebersichtEditor benutzt,
     * damit der Sachbearbeiter pro Rechnung kontrollieren kann, wie eine
     * Zahlungserinnerung / 1. / 2. Mahnung konkret aussehen würde — bevor das
     * automatische Mahnverfahren überhaupt scharf geschaltet wird.
     */
    @GetMapping("/{id}/mahnung-vorschau")
    public ResponseEntity<byte[]> mahnungVorschau(@PathVariable Long id, @RequestParam("stufe") Mahnstufe stufe) {
        try {
            byte[] pdf = autoMahnVersandService.generiereVorschauPdfFuerAusgangsRechnung(id, stufe);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=mahn-vorschau-" + id + ".pdf")
                    .body(pdf);
        } catch (IllegalArgumentException e) {
            log.warn("Mahn-Vorschau fuer Dokument {} fehlgeschlagen: {}", id, e.getMessage());
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * PDF für ein gebuchtes Dokument speichern.
     * Wird vom Frontend nach PDF-Generierung aufgerufen, damit der Offene-Posten-Eintrag
     * direkt auf die PDF-Datei verweist statt auf den Document-Editor.
     *
     * <p>Jeder Export (finaler Druck, PDF-Export, E-Mail) landet hier. Danach wird ein Stand
     * festgehalten, wenn sich der Inhalt seit dem letzten Stand geändert hat
     * ({@link DokumentStandService#festhaltenNachExport}). Scheitert das, bleibt der Export
     * trotzdem gültig – der Fehler wird nur protokolliert.</p>
     */
    @PostMapping("/{id}/pdf-speichern")
    public ResponseEntity<?> pdfSpeichern(@PathVariable Long id, @RequestBody byte[] pdfBytes,
                                          Authentication authentication) {
        try {
            if (pdfBytes == null || pdfBytes.length == 0) {
                return ResponseEntity.badRequest().body("Keine PDF-Daten erhalten");
            }
            String dateiname = service.speicherePdfFuerDokument(id, pdfBytes);
            standNachExportFesthalten(id, FrontendUserPrincipal.idAus(authentication), dateiname);
            return ResponseEntity.ok(Map.of("dateiname", dateiname));
        } catch (ObjectOptimisticLockingFailureException e) {
            // Versionskonflikt: NICHT hier abfangen, sondern an den globalen
            // RestExceptionHandler durchreichen -- der macht daraus sauber 409
            // mit der Handwerker-Meldung statt 400 wie ein gewoehnlicher Fehler.
            throw e;
        } catch (ResponseStatusException e) {
            // Fachliche Meldung mit Status: als JSON {message} über den RestExceptionHandler.
            throw e;
        } catch (RuntimeException e) {
            log.error("Fehler beim Speichern der PDF für Dokument {}: {}", id, e.getMessage(), e);
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /**
     * PDF für ein AusgangsGeschaeftsDokument abrufen (Fallback für alte Einträge).
     * Gibt immer 404 zurück: gespeicherte PDFs kommen über den Offenen Posten bzw. die Stände.
     */
    @GetMapping("/{id}/pdf")
    public ResponseEntity<?> getPdf(@PathVariable Long id) {
        return ResponseEntity.status(404).body("PDF nicht verfügbar. Bitte exportieren Sie das Dokument erneut.");
    }

    private void standNachExportFesthalten(Long id, Long benutzerId, String dateiname) {
        try {
            standService.festhaltenNachExport(id, benutzerId, dateiname);
        } catch (RuntimeException e) {
            log.error("Stand für Dokument {} konnte nach dem Export nicht festgehalten werden: {}", id, e.getMessage(), e);
        }
    }
}
