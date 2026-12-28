package org.example.kalkulationsprogramm.controller;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.example.kalkulationsprogramm.service.zeitbuchung.ZeitbuchungAnzeige;
import org.example.kalkulationsprogramm.service.zeitbuchung.ZeitbuchungBearbeitung;
import org.example.kalkulationsprogramm.service.zeitbuchung.ZeitkorrekturRecht;
import org.example.kalkulationsprogramm.service.zeitbuchung.ZeitkorrekturRegel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Zeitbuchungen in der Zeitverwaltung am PC: Monatsliste, Nachtragen, Ändern und Stornieren sowie
 * Verlauf und Änderungsgründe. Die Fachlogik (GoBD-Verlauf, Monatssperre, Stundensatz) liegt in
 * {@link ZeitbuchungBearbeitung}; hier nur Eingabe, Bearbeiter aus der Anmeldung (nie aus dem
 * Request) und Antwort: 400 ohne Änderungsgrund, 409 bei festgeschriebenem Monat, jeweils als
 * {@code {error}}. Welche Tage der Angemeldete ändern darf, sagt {@link ZeitkorrekturRegel} (sonst 403
 * {@code {message}}). Nicht zu verwechseln mit {@code ZeiterfassungApiController} (Handy-App). Aus dem
 * früheren {@code ZeitverwaltungController} ausgelagert (Issue #451).
 */
@RestController
@RequestMapping("/api/zeitverwaltung")
@RequiredArgsConstructor
public class ZeitbuchungController {

    static final String ENDE_VOR_BEGINN = ZeitbuchungBearbeitung.ENDE_VOR_BEGINN;

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final ZeitbuchungAuditService auditService;
    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;
    private final ZeitbuchungBearbeitung bearbeitung;
    private final ZeitkorrekturRegel zeitkorrekturRegel;

    /** Alle Zeitbuchungen eines Mitarbeiters in einem Monat. */
    @GetMapping("/buchungen")
    public ResponseEntity<List<Map<String, Object>>> getBuchungen(
            @RequestParam Long mitarbeiterId,
            @RequestParam int jahr,
            @RequestParam int monat) {
        LocalDateTime start = LocalDateTime.of(jahr, monat, 1, 0, 0);
        LocalDateTime end = YearMonth.of(jahr, monat).atEndOfMonth().atTime(23, 59, 59);

        List<Map<String, Object>> result = zeitbuchungRepository
                .findByMitarbeiterIdAndStartZeitAfter(mitarbeiterId, start).stream()
                .filter(b -> b.getStartZeit() != null
                        && b.getStartZeit().isBefore(end)
                        && b.getStartZeit().isAfter(start.minusSeconds(1)))
                .map(ZeitbuchungAnzeige::alsMap)
                .toList();
        return ResponseEntity.ok(result);
    }

    /** Welche Tage der Angemeldete ändern darf; die Oberfläche sperrt danach ihre Knöpfe. */
    @GetMapping("/zeitkorrektur-regel")
    public ZeitkorrekturRecht zeitkorrekturRegel(Authentication authentication) {
        return zeitkorrekturRegel.fuer(authentication);
    }

    /** Ändert eine Zeitbuchung; {@code aenderungsgrund} im Body ist Pflicht (GoBD). */
    @PutMapping("/buchungen/{id}")
    public ResponseEntity<Map<String, Object>> updateBuchung(
            @PathVariable Long id,
            @RequestBody Map<String, Object> data,
            Authentication authentication) {
        String aenderungsgrund = (String) data.get("aenderungsgrund");
        if (aenderungsgrund == null || aenderungsgrund.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Änderungsgrund ist ein Pflichtfeld"));
        }
        Mitarbeiter bearbeiter = angemeldeterMitarbeiter.bearbeiter(authentication);
        try {
            return ResponseEntity.ok(ZeitbuchungAnzeige.alsMap(
                    bearbeitung.aendern(id, data, aenderungsgrund, bearbeiter, zeitkorrekturRegel.fuer(authentication))));
        } catch (ZeitbuchungBearbeitung.MonatFestgeschrieben e) {
            return festgeschrieben(e);
        }
    }

    /** Storniert eine Zeitbuchung (kein hartes Löschen ohne Verlauf). */
    @DeleteMapping("/buchungen/{id}")
    public ResponseEntity<Map<String, Object>> deleteBuchung(
            @PathVariable Long id,
            @RequestParam(required = false) String grund,
            Authentication authentication) {
        Mitarbeiter bearbeiter = angemeldeterMitarbeiter.bearbeiter(authentication);
        try {
            bearbeitung.stornieren(id, grund, bearbeiter, zeitkorrekturRegel.fuer(authentication));
            return ResponseEntity.noContent().build();
        } catch (ZeitbuchungBearbeitung.MonatFestgeschrieben e) {
            return festgeschrieben(e);
        }
    }

    /** Vollständige Änderungshistorie einer Zeitbuchung. */
    @GetMapping("/buchungen/{id}/historie")
    public ResponseEntity<List<Map<String, Object>>> getBuchungHistorie(@PathVariable Long id) {
        return ResponseEntity.ok(auditService.getHistorie(id));
    }

    /** Alle verfügbaren Änderungsgründe für das Dropdown. */
    @GetMapping("/aenderungsgruende")
    public ResponseEntity<List<Map<String, Object>>> getAenderungsgruende() {
        return ResponseEntity.ok(auditService.getAenderungsgruende());
    }

    /** Erstellt eine neue Zeitbuchung (201). Ohne zugeordneten Mitarbeiter 403. */
    @PostMapping("/buchungen")
    public ResponseEntity<Map<String, Object>> createBuchung(@RequestBody Map<String, Object> data,
            Authentication authentication) {
        Mitarbeiter bearbeiter = angemeldeterMitarbeiter.bearbeiter(authentication);
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ZeitbuchungAnzeige.alsMap(bearbeitung.nachtragen(data, bearbeiter, zeitkorrekturRegel.fuer(authentication))));
        } catch (ZeitbuchungBearbeitung.MonatFestgeschrieben e) {
            return festgeschrieben(e);
        }
    }

    private static ResponseEntity<Map<String, Object>> festgeschrieben(ZeitbuchungBearbeitung.MonatFestgeschrieben e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }
}
