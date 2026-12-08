package org.example.kalkulationsprogramm.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.dto.Feiertag.FeiertagAendernRequest;
import org.example.kalkulationsprogramm.dto.Feiertag.FeiertagAnlegenRequest;
import org.example.kalkulationsprogramm.dto.Feiertag.FeiertagDto;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Feiertage der Zeitverwaltung: lesen (jeder Angemeldete, {@code /feiertage/zwischen} auch die
 * Handy-App) und pflegen (Anlegen, Ändern, Löschen, Neu laden – nur Admin, siehe
 * {@code SecurityConfig}). Aus dem früheren {@code ZeitverwaltungController} ausgelagert
 * (Issue #451); Pfade und Rechte unverändert.
 */
@RestController
@RequestMapping("/api/zeitverwaltung")
@RequiredArgsConstructor
public class FeiertagController {

    private final FeiertagService feiertagService;

    /** Alle Feiertage des eingestellten Bundeslands, auch abgeschaltete (Feiertage-Seite). */
    @GetMapping("/feiertage")
    public ResponseEntity<List<FeiertagDto>> getFeiertage(@RequestParam int jahr) {
        return ResponseEntity.ok(feiertagService.getFeiertageZurVerwaltung(jahr).stream()
                .map(FeiertagDto::von)
                .toList());
    }

    /**
     * Aktive Feiertage in einem Datumsbereich.
     * Für die mobile App: Prüfung vor Urlaubsantrag.
     */
    @GetMapping("/feiertage/zwischen")
    public ResponseEntity<List<Map<String, String>>> getFeiertageZwischen(
            @RequestParam String von,
            @RequestParam String bis) {
        LocalDate vonDatum = LocalDate.parse(von);
        LocalDate bisDatum = LocalDate.parse(bis);
        return ResponseEntity.ok(feiertagService.getFeiertageZwischen(vonDatum, bisDatum).stream()
                .map(f -> Map.of(
                        "datum", f.getDatum().toString(),
                        "bezeichnung", f.getBezeichnung(),
                        "halbTag", String.valueOf(f.isHalbTag())))
                .toList());
    }

    /** Lädt die gesetzlichen Feiertage neu; eigene Feiertage und Anpassungen bleiben (nur Admin). */
    @PostMapping("/feiertage/regenerieren")
    public ResponseEntity<List<FeiertagDto>> regeneriereFeiertage(
            @RequestParam int vonJahr,
            @RequestParam int bisJahr) {
        if (vonJahr < 2000 || bisJahr > 2100 || bisJahr < vonJahr || bisJahr - vonJahr > 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte einen gültigen Zeitraum angeben.");
        }
        return ResponseEntity.ok(feiertagService.regeneriereFeiertage(vonJahr, bisJahr).stream()
                .map(FeiertagDto::von)
                .toList());
    }

    /** Eigenen Feiertag anlegen (nur Admin). */
    @PostMapping("/feiertage")
    public ResponseEntity<FeiertagDto> legeFeiertagAn(@RequestBody FeiertagAnlegenRequest request) {
        return ResponseEntity.ok(FeiertagDto.von(
                feiertagService.anlegen(request.datum(), request.bezeichnung(), request.halbTag())));
    }

    /** Halber Tag / abgeschaltet setzen (nur Admin). */
    @PutMapping("/feiertage/{id}")
    public ResponseEntity<FeiertagDto> aendereFeiertag(@PathVariable Long id,
            @RequestBody FeiertagAendernRequest request) {
        return ResponseEntity.ok(FeiertagDto.von(
                feiertagService.aendern(gueltigeId(id), request.halbTag(), request.aktiv())));
    }

    /** Eigenen Feiertag löschen (nur Admin). */
    @DeleteMapping("/feiertage/{id}")
    public ResponseEntity<Void> loescheFeiertag(@PathVariable Long id) {
        feiertagService.loeschen(gueltigeId(id));
        return ResponseEntity.noContent().build();
    }

    private static Long gueltigeId(Long id) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Feiertag nicht gefunden.");
        }
        return id;
    }
}
