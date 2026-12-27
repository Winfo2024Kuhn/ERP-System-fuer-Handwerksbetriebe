package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.dto.TeamAbwesenheitDto;
import org.example.kalkulationsprogramm.service.AbwesenheitService;
import org.example.kalkulationsprogramm.service.teamkalender.TeamAbwesenheiten;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller für Abwesenheiten.
 * Ermöglicht direkte Buchung von Urlaub, Krankheit, Fortbildung ohne
 * Urlaubsantrag.
 */
@RestController
@RequestMapping("/api/abwesenheit")
@RequiredArgsConstructor
public class AbwesenheitController {

    private static final String NUR_ADMIN = "Abwesenheiten trägt nur ein Admin ein. Deinen Urlaub beantragst du unter Urlaubsanträge.";

    private final AbwesenheitService abwesenheitService;
    private final TeamAbwesenheiten teamAbwesenheiten;

    /**
     * Bucht eine neue Abwesenheit für einen Mitarbeiter.
     * 
     * Body: {
     * "mitarbeiterId": 1,
     * "datum": "2025-12-24",
     * "typ": "URLAUB",
     * "halberTag": false
     * }
     */
    @PostMapping
    @NurAdminAmPc(NUR_ADMIN)
    public ResponseEntity<?> bucheAbwesenheit(@RequestBody Map<String, Object> body) {
        Long mitarbeiterId;
        LocalDate datum;
        AbwesenheitsTyp typ;
        boolean halberTag;
        BigDecimal stunden;
        try {
            mitarbeiterId = ((Number) body.get("mitarbeiterId")).longValue();
            datum = LocalDate.parse((String) body.get("datum"));
            typ = AbwesenheitsTyp.valueOf((String) body.get("typ"));
            halberTag = body.get("halberTag") != null && (Boolean) body.get("halberTag");
            stunden = body.get("stunden") != null ? new BigDecimal(body.get("stunden").toString()) : null;
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Die Angaben zur Abwesenheit sind unvollständig oder ungültig.");
        }

        // Fehler als ApiError (message): 400 bei Regelverstoß, 409 „Monat festgeschrieben"
        // wirft der Service selbst als ResponseStatusException und läuft hier durch
        // (Issue #269, Punkt 8) – vorher landete er im Sammel-catch als 500.
        Abwesenheit abwesenheit;
        try {
            abwesenheit = abwesenheitService.bucheAbwesenheit(mitarbeiterId, datum, typ, halberTag, stunden);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "id", abwesenheit.getId(),
                "datum", abwesenheit.getDatum().toString(),
                "typ", abwesenheit.getTyp().name(),
                "stunden", abwesenheit.getStunden(),
                "notiz", abwesenheit.getNotiz() != null ? abwesenheit.getNotiz() : ""));
    }

    /**
     * Gibt alle Abwesenheiten eines Mitarbeiters zurück.
     */
    @GetMapping("/mitarbeiter/{mitarbeiterId}")
    public ResponseEntity<List<Map<String, Object>>> getAbwesenheitenByMitarbeiter(
            @PathVariable Long mitarbeiterId,
            @RequestParam(required = false) String von,
            @RequestParam(required = false) String bis) {

        List<Abwesenheit> abwesenheiten;
        if (von != null && bis != null) {
            abwesenheiten = abwesenheitService.getAbwesenheitenByMitarbeiterAndZeitraum(
                    mitarbeiterId, LocalDate.parse(von), LocalDate.parse(bis));
        } else {
            abwesenheiten = abwesenheitService.getAbwesenheitenByMitarbeiter(mitarbeiterId);
        }

        List<Map<String, Object>> result = abwesenheiten.stream()
                .map(AbwesenheitController::alsMap)
                .toList();

        return ResponseEntity.ok(result);
    }

    /** Direkt gebuchte und automatische Tage haben keinen Antrag; {@code Map.of} verträgt dafür kein {@code null}. */
    private static Map<String, Object> alsMap(Abwesenheit a) {
        Map<String, Object> tag = new LinkedHashMap<>();
        tag.put("id", a.getId());
        tag.put("datum", a.getDatum().toString());
        tag.put("typ", a.getTyp().name());
        tag.put("stunden", a.getStunden());
        tag.put("notiz", a.getNotiz() != null ? a.getNotiz() : "");
        tag.put("urlaubsantragId", a.getUrlaubsantrag() != null ? a.getUrlaubsantrag().getId() : null);
        return tag;
    }

    /**
     * Team-Kalender: alle Abwesenheitstage aller Mitarbeiter im Zeitraum, je Tag mit
     * zusammenhängendem Block, Antrag und Notiz ({@link TeamAbwesenheiten}). Jeder
     * sieht, wer wann abwesend ist – den Grund „Krankheit" (und dessen Notiz) aber nur
     * Berechtigte; alle anderen bekommen {@code typ = "ABWESEND"} (Issue #268).
     * Ungültiges Datum, Jahr außerhalb 2000–2100, „bis“ vor „von“ oder mehr als
     * 400 Tage → 400 {@code {message}}.
     */
    @GetMapping("/team")
    public List<TeamAbwesenheitDto> getTeamAbwesenheiten(
            @RequestParam String von,
            @RequestParam String bis,
            Authentication authentication) {
        return teamAbwesenheiten.fuerZeitraum(von, bis, authentication);
    }

    /**
     * Löscht eine Abwesenheit.
     */
    @DeleteMapping("/{id}")
    @NurAdminAmPc(NUR_ADMIN)
    public ResponseEntity<?> loescheAbwesenheit(@PathVariable Long id) {
        try {
            abwesenheitService.loescheAbwesenheit(id);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
