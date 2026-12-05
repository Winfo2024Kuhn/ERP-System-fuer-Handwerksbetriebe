package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.service.LohnabrechnungService;
import org.example.kalkulationsprogramm.service.lohn.KeinLohnVermerk;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungNachtrag;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;

/**
 * REST Controller für Lohnabrechnungen. Alle Endpunkte nur für Admins und die Geschäftsführung
 * ({@link LohnZugriff}, in der SecurityConfig), außer {@code GET /berechtigung}.
 */
@RestController
@RequestMapping("/api/lohnabrechnungen")
@RequiredArgsConstructor
public class LohnabrechnungController {

    private final LohnabrechnungService lohnabrechnungService;
    private final LohnabrechnungNachtrag lohnabrechnungNachtrag;
    private final KeinLohnVermerk keinLohnVermerk;
    private final LohnZugriff lohnZugriff;

    /** Antwort auf „Darf ich Lohndaten sehen?“. */
    public record LohnBerechtigung(boolean darfLohnSehen) {
    }

    /** Monat eines Mitarbeiters für den Vermerk „Kein Lohn in diesem Monat“. */
    public record KeinLohnAnfrage(Long mitarbeiterId, Integer jahr, Integer monat) {
    }

    /**
     * Darf der Angemeldete Lohndaten sehen (Admin oder Geschäftsführung)? Für jeden Angemeldeten,
     * nie 403 – die Oberfläche blendet damit Lohn-Bereiche ein oder aus.
     */
    @GetMapping("/berechtigung")
    public LohnBerechtigung berechtigung(Authentication authentication) {
        return new LohnBerechtigung(lohnZugriff.darfLohnSehen(authentication));
    }

    /**
     * Lohn von Hand nachtragen (multipart/form-data). Pflichtfelder prüft der Service, damit die
     * Meldungen in Handwerker-Sprache kommen. 201 mit der Abrechnung, 400/404/409 mit {@code message}.
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LohnabrechnungDto> nachtragen(
            @RequestParam(required = false) Long mitarbeiterId,
            @RequestParam(required = false) Integer jahr,
            @RequestParam(required = false) Integer monat,
            @RequestParam(required = false) BigDecimal bruttolohn,
            @RequestPart(name = "datei", required = false) MultipartFile datei) {
        LohnabrechnungDto dto = lohnabrechnungNachtrag.nachtragen(mitarbeiterId, jahr, monat, bruttolohn, datei);
        return ResponseEntity.created(URI.create("/api/lohnabrechnungen/" + dto.getId())).body(dto);
    }

    /** Vermerk „Kein Lohn in diesem Monat“ setzen (idempotent). */
    @PutMapping("/kein-lohn")
    public ResponseEntity<Void> keinLohnSetzen(@RequestBody KeinLohnAnfrage anfrage) {
        keinLohnVermerk.setzen(anfrage.mitarbeiterId(), anfrage.jahr(), anfrage.monat());
        return ResponseEntity.noContent().build();
    }

    /** Vermerk „Kein Lohn in diesem Monat“ entfernen (idempotent). */
    @DeleteMapping("/kein-lohn")
    public ResponseEntity<Void> keinLohnEntfernen(@RequestParam Long mitarbeiterId, @RequestParam Integer jahr,
            @RequestParam Integer monat) {
        keinLohnVermerk.entfernen(mitarbeiterId, jahr, monat);
        return ResponseEntity.noContent().build();
    }

    /**
     * Findet alle Lohnabrechnungen eines Mitarbeiters.
     */
    @GetMapping("/mitarbeiter/{mitarbeiterId}")
    public ResponseEntity<List<LohnabrechnungDto>> getByMitarbeiter(@PathVariable Long mitarbeiterId) {
        return ResponseEntity.ok(lohnabrechnungService.findByMitarbeiterId(mitarbeiterId));
    }

    /**
     * Findet alle Lohnabrechnungen eines Jahres.
     */
    @GetMapping("/jahr/{jahr}")
    public ResponseEntity<List<LohnabrechnungDto>> getByJahr(@PathVariable Integer jahr) {
        return ResponseEntity.ok(lohnabrechnungService.findByJahr(jahr));
    }

    /**
     * Findet alle Lohnabrechnungen eines Steuerberaters in einem Jahr.
     */
    @GetMapping("/steuerberater/{steuerberaterId}/jahr/{jahr}")
    public ResponseEntity<List<LohnabrechnungDto>> getBySteuerberaterAndJahr(
            @PathVariable Long steuerberaterId, @PathVariable Integer jahr) {
        return ResponseEntity.ok(lohnabrechnungService.findBySteuerberaterAndJahr(steuerberaterId, jahr));
    }

    /**
     * Findet alle verfügbaren Jahre.
     */
    @GetMapping("/jahre")
    public ResponseEntity<List<Integer>> getAvailableYears() {
        return ResponseEntity.ok(lohnabrechnungService.findAvailableYears());
    }

    /**
     * Findet eine Lohnabrechnung nach ID.
     */
    @GetMapping("/{id}")
    public ResponseEntity<LohnabrechnungDto> getById(@PathVariable Long id) {
        LohnabrechnungDto dto = lohnabrechnungService.findById(id);
        if (dto == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(dto);
    }

    /**
     * Lädt die PDF einer Lohnabrechnung herunter.
     */
    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> downloadPdf(@PathVariable Long id) {
        try {
            return lohnabrechnungService.findPdf(id)
                    .map(pdf -> {
                        try {
                            Resource resource = new UrlResource(pdf.pfad().toUri());
                            return ResponseEntity.ok()
                                    .contentType(MediaType.APPLICATION_PDF)
                                    .header(HttpHeaders.CONTENT_DISPOSITION,
                                            "inline; filename=\"" + pdf.anzeigeName() + "\"")
                                    .body(resource);
                        } catch (Exception e) {
                            return ResponseEntity.internalServerError().<Resource>build();
                        }
                    })
                    .orElse(ResponseEntity.notFound().build());
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Löscht eine Lohnabrechnung.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        lohnabrechnungService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
