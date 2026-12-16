package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.service.baustellenblatt.BaustellenblattPdf;
import org.example.kalkulationsprogramm.service.baustellenblatt.BaustellenblattPdfService;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Baustellenblatt (PDF zum Ausdrucken, mit Karo für Skizzen) für Projekt und Anfrage. Eigener
 * schlanker Controller, damit {@code ProjektController} und {@code AnfrageController} nicht weiter
 * wachsen. Rechte wie beim Lesen von Projekt bzw. Anfrage: jede angemeldete PC-Sitzung; die
 * Handy-App kommt nicht heran (nicht in {@code MobileApiPolicy}). Unbekannte ID → 404 {@code {message}}.
 */
@RestController
@RequiredArgsConstructor
public class BaustellenblattController {

    private final BaustellenblattPdfService baustellenblattPdfService;

    @GetMapping(value = "/api/projekte/{id}/baustellenblatt.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> fuerProjekt(@PathVariable Long id) {
        return alsPdf(baustellenblattPdfService.fuerProjekt(id));
    }

    @GetMapping(value = "/api/anfragen/{id}/baustellenblatt.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> fuerAnfrage(@PathVariable Long id) {
        return alsPdf(baustellenblattPdfService.fuerAnfrage(id));
    }

    private static ResponseEntity<byte[]> alsPdf(BaustellenblattPdf blatt) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(blatt.dateiname()).build().toString())
                .body(blatt.inhalt());
    }
}
