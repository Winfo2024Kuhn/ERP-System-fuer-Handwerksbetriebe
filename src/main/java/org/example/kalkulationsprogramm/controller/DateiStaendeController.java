package org.example.kalkulationsprogramm.controller;

import java.nio.charset.StandardCharsets;

import org.example.kalkulationsprogramm.dto.dateistaende.DateiStaendeDto;
import org.example.kalkulationsprogramm.dto.dateistaende.StaendeSchaltenDto;
import org.example.kalkulationsprogramm.service.dateistaende.StaendeAnzeige;
import org.example.kalkulationsprogramm.service.dateistaende.StaendeVerwaltung;
import org.example.kalkulationsprogramm.service.dateistaende.StandDownload;
import org.example.kalkulationsprogramm.service.dateistaende.StandWiederherstellung;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Frühere Stände von Excel-, HiCAD- und Tenado-Dateien an Projekten und Anfragen ({@code docs/datei-staende-api.md}).
 * Nur am PC, die Handy-App hat keinen Zugang.
 */
@RestController
@RequestMapping("/api/datei-staende/{dateiname}")
@RequiredArgsConstructor
public class DateiStaendeController {

    private final StaendeAnzeige anzeige;
    private final StaendeVerwaltung verwaltung;
    private final StandWiederherstellung wiederherstellung;
    private final StandDownload download;

    @GetMapping
    public DateiStaendeDto zeige(@PathVariable String dateiname) {
        return anzeige.zeige(dateiname);
    }

    @PutMapping
    public DateiStaendeDto schalte(@PathVariable String dateiname, @Valid @RequestBody StaendeSchaltenDto wunsch) {
        verwaltung.schalte(dateiname, wunsch.aktiv());
        return anzeige.zeige(dateiname);
    }

    @PostMapping("/{standId}/wiederherstellen")
    public DateiStaendeDto stelleWiederHer(@PathVariable String dateiname, @PathVariable Long standId) {
        wiederherstellung.stelleWiederHer(dateiname, standId);
        return anzeige.zeige(dateiname);
    }

    @GetMapping("/{standId}/download")
    public ResponseEntity<Resource> ladeHerunter(@PathVariable String dateiname, @PathVariable Long standId) {
        StandDownload.Datei datei = download.oeffne(dateiname, standId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(datei.groesse())
                .cacheControl(CacheControl.noCache().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(datei.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(new InputStreamResource(datei.inhalt()));
    }
}
