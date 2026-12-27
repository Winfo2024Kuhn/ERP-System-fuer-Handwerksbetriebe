package org.example.kalkulationsprogramm.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.ZeitkontoStatusDto;
import org.example.kalkulationsprogramm.dto.ZeitkontoWechselDto;
import org.example.kalkulationsprogramm.dto.ZeitkontoWechselErgebnisDto;
import org.example.kalkulationsprogramm.service.MonatsSaldoWarmupService;
import org.example.kalkulationsprogramm.service.ZeitkontoWechselService;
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
 * Zeitkonten der Mitarbeiter (Stand, Wechsel mit Vorschau, Ausschalten) und das Neu-Befüllen des
 * MonatsSaldo-Zwischenspeichers, am PC nur für Admins. Aus dem früheren {@code ZeitverwaltungController} ausgelagert
 * (Issue #451).
 */
@RestController
@NurAdminAmPc(ZeitkontoController.NUR_ADMIN)
@RequestMapping("/api/zeitverwaltung")
@RequiredArgsConstructor
public class ZeitkontoController {

    static final String NUR_ADMIN = "Zeitkonten sehen und ändern nur Admins.";

    private final ZeitkontoWechselService wechselService;
    private final MonatsSaldoWarmupService monatsSaldoWarmupService;

    @GetMapping("/zeitkonten")
    public List<ZeitkontoStatusDto> getAlleZeitkonten() {
        return wechselService.alle();
    }

    @GetMapping("/zeitkonten/{mitarbeiterId}")
    public ZeitkontoStatusDto getZeitkonto(@PathVariable Long mitarbeiterId) {
        return wechselService.status(mitarbeiterId);
    }

    @PostMapping("/zeitkonten/{mitarbeiterId}/vorschau")
    public ZeitkontoWechselErgebnisDto vorschau(@PathVariable Long mitarbeiterId,
            @Valid @RequestBody ZeitkontoWechselDto request) {
        return wechselService.vorschau(mitarbeiterId, request);
    }

    @PutMapping("/zeitkonten/{mitarbeiterId}")
    public ZeitkontoWechselErgebnisDto updateZeitkonto(@PathVariable Long mitarbeiterId,
            @Valid @RequestBody ZeitkontoWechselDto request) {
        return wechselService.uebernehmen(mitarbeiterId, request);
    }

    @PostMapping("/zeitkonten/uebernehmen")
    public List<ZeitkontoWechselErgebnisDto> mehrereZeitkonten(
            @Valid @RequestBody ZeitkontoWechselErgebnisDto.Mehrere request) {
        return wechselService.mehrere(request);
    }

    @PostMapping("/zeitkonten/{mitarbeiterId}/ausschalten")
    public ZeitkontoStatusDto ausschalten(@PathVariable Long mitarbeiterId,
            @Valid @RequestBody ZeitkontoWechselDto.Ausschalten request) {
        return wechselService.ausschalten(mitarbeiterId, request);
    }

    /**
     * Befüllt den MonatsSaldo-Cache für alle aktiven Mitarbeiter (nur Admin, siehe
     * {@code SecurityConfig.ADMIN_MASSENLAEUFE}).
     */
    @PostMapping("/saldo-cache/warmup")
    public ResponseEntity<Map<String, Object>> warmupSaldoCache() {
        long start = System.currentTimeMillis();
        monatsSaldoWarmupService.warmupCache();
        long dauer = System.currentTimeMillis() - start;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "ok");
        result.put("message", "MonatsSaldo-Cache wurde erfolgreich befüllt");
        result.put("dauerMs", dauer);
        return ResponseEntity.ok(result);
    }
}
