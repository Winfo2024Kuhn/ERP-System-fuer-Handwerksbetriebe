package org.example.kalkulationsprogramm.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.ErfassungsQuelle;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.dto.Feiertag.FeiertagAendernRequest;
import org.example.kalkulationsprogramm.dto.Feiertag.FeiertagAnlegenRequest;
import org.example.kalkulationsprogramm.dto.Feiertag.FeiertagDto;
import org.example.kalkulationsprogramm.dto.ZeitkontoStatusDto;
import org.example.kalkulationsprogramm.dto.ZeitkontoWechselDto;
import org.example.kalkulationsprogramm.dto.ZeitkontoWechselErgebnisDto;
import org.example.kalkulationsprogramm.service.ZeitkontoWechselService;
import jakarta.validation.Valid;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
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
 * Controller für die Zeiterfassungs-Verwaltung im PC-Frontend.
 * Nicht zu verwechseln mit ZeiterfassungApiController (für PWA).
 */
@RestController
@RequestMapping("/api/zeitverwaltung")
@RequiredArgsConstructor
public class ZeitverwaltungController {

    static final String ENDE_VOR_BEGINN = "Das Ende der Buchung muss nach dem Beginn liegen. "
            + "Buchungen über Mitternacht bitte auf zwei Tage aufteilen.";

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final AbwesenheitRepository abwesenheitRepository;
    private final MitarbeiterRepository mitarbeiterRepository;
    private final FeiertagService feiertagService;
    private final ZeitkontoService zeitkontoService;
    private final ZeitkontoWechselService wechselService;
    private final TagesSollService tagesSollService;
    private final org.example.kalkulationsprogramm.service.ProjektAuswertungPdfService projektAuswertungPdfService;
    private final org.example.kalkulationsprogramm.repository.ProjektRepository projektRepository;
    private final org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository arbeitsgangStundensatzRepository;
    private final org.example.kalkulationsprogramm.repository.ArbeitsgangRepository arbeitsgangRepository;
    private final ZeitbuchungAuditService auditService;
    private final org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService angemeldeterMitarbeiter;
    private final org.example.kalkulationsprogramm.service.MonatsSaldoService monatsSaldoService;
    private final org.example.kalkulationsprogramm.service.MonatsSaldoWarmupService monatsSaldoWarmupService;

    // ==================== Zeitbuchungen ====================

    /**
     * Gibt alle Zeitbuchungen für einen Mitarbeiter in einem Monat zurück.
     */
    @GetMapping("/buchungen")
    public ResponseEntity<List<Map<String, Object>>> getBuchungen(
            @RequestParam Long mitarbeiterId,
            @RequestParam int jahr,
            @RequestParam int monat) {

        LocalDateTime start = LocalDateTime.of(jahr, monat, 1, 0, 0);
        LocalDateTime end = YearMonth.of(jahr, monat).atEndOfMonth().atTime(23, 59, 59);

        List<Zeitbuchung> buchungen = zeitbuchungRepository
                .findByMitarbeiterIdAndStartZeitAfter(mitarbeiterId, start);

        // Filter für den Monat
        List<Map<String, Object>> result = buchungen.stream()
                .filter(b -> b.getStartZeit() != null &&
                        b.getStartZeit().isBefore(end) &&
                        b.getStartZeit().isAfter(start.minusSeconds(1)))
                .map(this::buchungToMap)
                .collect(Collectors.toList());

        return ResponseEntity.ok(result);
    }

    /**
     * Aktualisiert eine Zeitbuchung (GoBD-konform mit Audit-Trail).
     * Erwartet: aenderungsgrund im Request-Body. Der Bearbeiter im Protokoll ist der
     * Mitarbeiter des angemeldeten Benutzers, nie ein Wert aus dem Request.
     */
    @PutMapping("/buchungen/{id}")
    @Transactional
    public ResponseEntity<?> updateBuchung(
            @PathVariable Long id,
            @RequestBody Map<String, Object> data,
            Authentication authentication) {

        String aenderungsgrund = (String) data.get("aenderungsgrund");

        // Validierung: Änderungsgrund ist Pflicht für GoBD-Konformität
        if (aenderungsgrund == null || aenderungsgrund.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Änderungsgrund ist ein Pflichtfeld"));
        }

        Mitarbeiter bearbeiter = angemeldeterMitarbeiter.bearbeiter(authentication);

        Zeitbuchung buchung = zeitbuchungRepository.findById(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Diese Zeitbuchung gibt es nicht mehr."));

        if (buchung.getStartZeit() != null && buchung.getMitarbeiter() != null) {
            int jahr = buchung.getStartZeit().getYear();
            int monat = buchung.getStartZeit().getMonthValue();
            if (monatsSaldoService.isMonatFestgeschrieben(buchung.getMitarbeiter().getId(), jahr, monat)) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                        .body(Map.of("error", "Dieser Monat ist bereits festgeschrieben. Bitte setzen Sie zuerst den Monatsabschluss zurück."));
            }
        }

        // Änderungen anwenden
        if (data.containsKey("startZeit")) {
            buchung.setStartZeit(LocalDateTime.parse((String) data.get("startZeit")));
        }
        if (data.containsKey("endeZeit")) {
            String endeZeitStr = (String) data.get("endeZeit");
            buchung.setEndeZeit(endeZeitStr != null ? LocalDateTime.parse(endeZeitStr) : null);
        }
        if (data.containsKey("notiz")) {
            buchung.setNotiz((String) data.get("notiz"));
        }

        // Projekt aktualisieren
        if (data.containsKey("projektId") && data.get("projektId") != null) {
            Long projektId = Long.valueOf(data.get("projektId").toString());
            org.example.kalkulationsprogramm.domain.Projekt neuesProjekt = projektRepository.findById(projektId)
                    .orElseThrow(() -> new IllegalArgumentException("Projekt nicht gefunden: " + projektId));
            buchung.setProjekt(neuesProjekt);
            // Bei Projektwechsel: Produktkategorie zurücksetzen (wird unten ggf. neu
            // gesetzt)
            buchung.setProjektProduktkategorie(null);
        }

        // Arbeitsgang aktualisieren
        if (data.containsKey("arbeitsgangId") && data.get("arbeitsgangId") != null) {
            Long arbeitsgangId = Long.valueOf(data.get("arbeitsgangId").toString());
            int buchungsJahr = buchung.getStartZeit() != null 
                    ? buchung.getStartZeit().getYear() 
                    : java.time.LocalDate.now().getYear();
            
            // Stundensatz für Buchungsjahr suchen, Fallback: nächstes verfügbares Jahr
            Optional<org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz> stundensatz = 
                    arbeitsgangStundensatzRepository.findTopByArbeitsgangIdAndJahrOrderByIdDesc(arbeitsgangId, buchungsJahr);
            if (stundensatz.isEmpty()) {
                // Fallback: Nächster verfügbarer Stundensatz (Jahr >= Buchungsjahr)
                stundensatz = arbeitsgangStundensatzRepository
                        .findTopByArbeitsgangIdAndJahrGreaterThanEqualOrderByJahrAsc(arbeitsgangId, buchungsJahr);
            }
            if (stundensatz.isEmpty()) {
                // Letzter Fallback: Neuester Stundensatz überhaupt
                stundensatz = arbeitsgangStundensatzRepository.findTopByArbeitsgangIdOrderByJahrDesc(arbeitsgangId);
            }
            stundensatz.ifPresent(buchung::setArbeitsgangStundensatz);
            
            // Direkten Arbeitsgang auch immer setzen
            arbeitsgangRepository.findById(arbeitsgangId)
                    .ifPresent(buchung::setArbeitsgang);
        }

        pruefeEndeNachBeginn(buchung);

        // anzahlInStunden neu berechnen wenn Start- und Endezeit vorhanden
        if (buchung.getStartZeit() != null && buchung.getEndeZeit() != null) {
            java.time.Duration dauer = java.time.Duration.between(buchung.getStartZeit(), buchung.getEndeZeit());
            BigDecimal stunden = BigDecimal.valueOf(dauer.toMinutes())
                    .divide(BigDecimal.valueOf(60), 2, java.math.RoundingMode.HALF_UP);
            buchung.setAnzahlInStunden(stunden);
        }

        // Produktkategorie setzen (NACH dem Projektwechsel!)
        if (data.containsKey("produktkategorieId")) {
            Object pkId = data.get("produktkategorieId");
            if (pkId != null) {
                Long produktkategorieId = Long.valueOf(pkId.toString());
                // Finde passendes ProjektProduktkategorie über das (ggf. neue) Projekt
                if (buchung.getProjekt() != null && buchung.getProjekt().getProjektProduktkategorien() != null) {
                    buchung.getProjekt().getProjektProduktkategorien().stream()
                            .filter(pk -> pk.getProduktkategorie() != null &&
                                    pk.getProduktkategorie().getId().equals(produktkategorieId))
                            .findFirst()
                            .ifPresentOrElse(
                                    buchung::setProjektProduktkategorie,
                                    () -> buchung.setProjektProduktkategorie(null));
                }
            } else {
                buchung.setProjektProduktkategorie(null);
            }
        }

        // Der Prüffall ist erledigt: Ein Mensch hat die Buchung angefasst, die
        // geschätzte Endezeit des Auto-Stops ist damit abgenickt oder korrigiert.
        // Sie soll nicht weiter in der Benachrichtigungs-Glocke hängen.
        buchung.setAutomatischBeendet(false);

        // WICHTIG: Erst Version erhöhen, dann Audit protokollieren!
        // Sonst Unique-Constraint-Fehler (Version 1 existiert bereits)
        buchung.markiereAlsGeaendert(bearbeiter);

        // AUDIT: Zustand mit NEUER Version protokollieren
        auditService.protokolliereAenderung(buchung, bearbeiter, ErfassungsQuelle.DESKTOP, aenderungsgrund);

        Zeitbuchung saved = zeitbuchungRepository.save(buchung);

        // MonatsSaldo-Cache invalidieren
        monatsSaldoService.invalidiereFuerDateTime(
                buchung.getMitarbeiter().getId(), buchung.getStartZeit());

        return ResponseEntity.ok(buchungToMap(saved));
    }

    /**
     * Storniert eine Zeitbuchung (GoBD-konform: kein hartes Löschen).
     * Für manuelle Löschung: Buchung bleibt mit Storno-Audit markiert. Der Bearbeiter
     * im Protokoll ist der Mitarbeiter des angemeldeten Benutzers.
     */
    @DeleteMapping("/buchungen/{id}")
    @Transactional
    public ResponseEntity<?> deleteBuchung(
            @PathVariable Long id,
            @RequestParam(required = false) String grund,
            Authentication authentication) {

        if (grund == null || grund.isBlank()) {
            grund = "Manuelle Löschung im Büro";
        }

        Mitarbeiter bearbeiter = angemeldeterMitarbeiter.bearbeiter(authentication);

        Zeitbuchung buchung = zeitbuchungRepository.findById(id).orElse(null);
        Long mitarbeiterId = null;
        java.time.LocalDateTime startZeit = null;
        if (buchung != null) {
            mitarbeiterId = buchung.getMitarbeiter().getId();
            startZeit = buchung.getStartZeit();

            if (startZeit != null && mitarbeiterId != null) {
                int jahr = startZeit.getYear();
                int monat = startZeit.getMonthValue();
                if (monatsSaldoService.isMonatFestgeschrieben(mitarbeiterId, jahr, monat)) {
                    return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                            .body(Map.of("error", "Dieser Monat ist bereits festgeschrieben. Bitte setzen Sie zuerst den Monatsabschluss zurück."));
                }
            }
            // WICHTIG: Erst Version erhöhen, dann Storno-Audit!
            buchung.markiereAlsGeaendert(bearbeiter);
            zeitbuchungRepository.save(buchung);

            // AUDIT: Stornierung mit NEUER Version protokollieren
            auditService.protokolliereStorno(buchung, bearbeiter, ErfassungsQuelle.DESKTOP, grund);
        }

        zeitbuchungRepository.deleteById(id);

        // MonatsSaldo-Cache invalidieren
        if (mitarbeiterId != null && startZeit != null) {
            monatsSaldoService.invalidiereFuerDateTime(mitarbeiterId, startZeit);
        }

        return ResponseEntity.noContent().build();
    }

    // ==================== GoBD-Audit Endpoints ====================

    /**
     * Gibt die vollständige Änderungshistorie einer Zeitbuchung zurück.
     */
    @GetMapping("/buchungen/{id}/historie")
    public ResponseEntity<List<Map<String, Object>>> getBuchungHistorie(@PathVariable Long id) {
        return ResponseEntity.ok(auditService.getHistorie(id));
    }

    /**
     * Gibt alle verfügbaren Änderungsgründe für das Dropdown zurück.
     */
    @GetMapping("/aenderungsgruende")
    public ResponseEntity<List<Map<String, Object>>> getAenderungsgruende() {
        return ResponseEntity.ok(auditService.getAenderungsgruende());
    }

    /**
     * Buchungen über Mitternacht gibt es nicht: Ein Ende vor (oder gleich) dem Beginn ergäbe
     * eine negative Dauer am selben Tag. Wirft eine Exception statt eine Antwort zu liefern,
     * damit {@code @Transactional} die schon gesetzten Felder zurückrollt.
     */
    static void pruefeEndeNachBeginn(Zeitbuchung buchung) {
        if (buchung.getStartZeit() != null && buchung.getEndeZeit() != null
                && !buchung.getEndeZeit().isAfter(buchung.getStartZeit())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, ENDE_VOR_BEGINN);
        }
    }

    /**
     * Erstellt eine neue Zeitbuchung.
     */
    @PostMapping("/buchungen")
    @Transactional // Buchung und Protokolleintrag gemeinsam oder gar nicht (GoBD)
    public ResponseEntity<Map<String, Object>> createBuchung(@RequestBody Map<String, Object> data,
            Authentication authentication) {
        // GoBD: Ohne zugeordneten Mitarbeiter kein Protokolleintrag möglich → ablehnen (403).
        Mitarbeiter bearbeiter = angemeldeterMitarbeiter.bearbeiter(authentication);
        Zeitbuchung buchung = new Zeitbuchung();

        // Typ früh setzen, um zu prüfen ob Projekt erforderlich ist
        BuchungsTyp typ = BuchungsTyp.ARBEIT; // Default
        if (data.containsKey("typ") && data.get("typ") != null) {
            String typStr = data.get("typ").toString();
            try {
                typ = BuchungsTyp.valueOf(typStr);
            } catch (IllegalArgumentException e) {
                typ = BuchungsTyp.ARBEIT;
            }
        }
        buchung.setTyp(typ);

        // Mitarbeiter setzen
        if (data.containsKey("mitarbeiterId")) {
            Long mitarbeiterId = Long.valueOf(data.get("mitarbeiterId").toString());
            Mitarbeiter mitarbeiter = mitarbeiterRepository.findById(mitarbeiterId)
                    .orElseThrow(() -> new IllegalArgumentException("Mitarbeiter nicht gefunden: " + mitarbeiterId));
            buchung.setMitarbeiter(mitarbeiter);
        }

        // Projekt setzen - nur für ARBEIT erforderlich, nicht für PAUSE
        if (data.containsKey("projektId") && data.get("projektId") != null) {
            Long projektId = Long.valueOf(data.get("projektId").toString());
            // -1 bedeutet "kein Projekt" (für Pausen)
            if (projektId > 0) {
                org.example.kalkulationsprogramm.domain.Projekt projekt = projektRepository.findById(projektId)
                        .orElseThrow(() -> new IllegalArgumentException("Projekt nicht gefunden: " + projektId));
                buchung.setProjekt(projekt);
            }
        } else if (typ != BuchungsTyp.PAUSE) {
            // Nur für ARBEIT ist projektId Pflicht
            throw new IllegalArgumentException("projektId ist erforderlich für Arbeitsbuchungen");
        }

        // Arbeitsgang/Stundensatz setzen
        if (data.containsKey("arbeitsgangId") && data.get("arbeitsgangId") != null) {
            Long arbeitsgangId = Long.valueOf(data.get("arbeitsgangId").toString());
            
            // Buchungsjahr aus Request-Daten extrahieren (buchung.getStartZeit() ist hier noch null!)
            int buchungsJahr = java.time.LocalDate.now().getYear(); // Default
            if (data.containsKey("startZeit") && data.get("startZeit") != null) {
                String startZeitStr = (String) data.get("startZeit");
                LocalDateTime parsedStart = LocalDateTime.parse(startZeitStr);
                buchungsJahr = parsedStart.getYear();
            }
            
            // Stundensatz für Buchungsjahr suchen, Fallback: nächstes verfügbares Jahr
            Optional<org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz> stundensatz = 
                    arbeitsgangStundensatzRepository.findTopByArbeitsgangIdAndJahrOrderByIdDesc(arbeitsgangId, buchungsJahr);
            if (stundensatz.isEmpty()) {
                // Fallback: Nächster verfügbarer Stundensatz (Jahr >= Buchungsjahr)
                stundensatz = arbeitsgangStundensatzRepository
                        .findTopByArbeitsgangIdAndJahrGreaterThanEqualOrderByJahrAsc(arbeitsgangId, buchungsJahr);
            }
            if (stundensatz.isEmpty()) {
                // Letzter Fallback: Neuester Stundensatz überhaupt
                stundensatz = arbeitsgangStundensatzRepository.findTopByArbeitsgangIdOrderByJahrDesc(arbeitsgangId);
            }
            stundensatz.ifPresent(buchung::setArbeitsgangStundensatz);
            
            // Direkten Arbeitsgang auch immer setzen
            arbeitsgangRepository.findById(arbeitsgangId)
                    .ifPresent(buchung::setArbeitsgang);
        }

        // ProjektProduktkategorie setzen (über Projekt-Kategorien)
        if (data.containsKey("produktkategorieId") && data.get("produktkategorieId") != null) {
            Long produktkategorieId = Long.valueOf(data.get("produktkategorieId").toString());
            org.example.kalkulationsprogramm.domain.Projekt p = buchung.getProjekt();
            if (p != null && p.getProjektProduktkategorien() != null) {
                p.getProjektProduktkategorien().stream()
                        .filter(pk -> pk.getProduktkategorie() != null &&
                                pk.getProduktkategorie().getId().equals(produktkategorieId))
                        .findFirst()
                        .ifPresent(buchung::setProjektProduktkategorie);
            }
        }

        // Zeiten setzen
        if (data.containsKey("startZeit")) {
            buchung.setStartZeit(LocalDateTime.parse((String) data.get("startZeit")));
        }
        if (data.containsKey("endeZeit") && data.get("endeZeit") != null) {
            buchung.setEndeZeit(LocalDateTime.parse((String) data.get("endeZeit")));
        }
        if (data.containsKey("notiz")) {
            buchung.setNotiz((String) data.get("notiz"));
        }

        pruefeEndeNachBeginn(buchung);

        // anzahlInStunden berechnen wenn Start- und Endezeit vorhanden
        if (buchung.getStartZeit() != null && buchung.getEndeZeit() != null) {
            java.time.Duration dauer = java.time.Duration.between(buchung.getStartZeit(), buchung.getEndeZeit());
            BigDecimal stunden = BigDecimal.valueOf(dauer.toMinutes())
                    .divide(BigDecimal.valueOf(60), 2, java.math.RoundingMode.HALF_UP);
            buchung.setAnzahlInStunden(stunden);
        }

        if (buchung.getStartZeit() != null && buchung.getMitarbeiter() != null) {
            int jahr = buchung.getStartZeit().getYear();
            int monat = buchung.getStartZeit().getMonthValue();
            if (monatsSaldoService.isMonatFestgeschrieben(buchung.getMitarbeiter().getId(), jahr, monat)) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                        .body(Map.of("error", "Dieser Monat ist bereits festgeschrieben. Bitte setzen Sie zuerst den Monatsabschluss zurück."));
            }
        }

        // GoBD-Felder der Erfassung wie in der Handy-App
        buchung.setErfasstVon(bearbeiter);
        buchung.setErfasstAm(LocalDateTime.now());
        buchung.setErfasstVia(ErfassungsQuelle.DESKTOP);
        buchung.setVersion(1);

        Zeitbuchung saved = zeitbuchungRepository.save(buchung);

        // AUDIT: Version 1 protokollieren – sonst beginnt die Historie erst mit der ersten Änderung.
        auditService.protokolliereErstellung(saved, bearbeiter, ErfassungsQuelle.DESKTOP);

        // MonatsSaldo-Cache invalidieren
        monatsSaldoService.invalidiereFuerDateTime(
                saved.getMitarbeiter().getId(), saved.getStartZeit());

        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).body(buchungToMap(saved));
    }

    // ==================== Kalender-Übersicht ====================

    /**
     * Gibt Kalenderdaten für einen Monat zurück (mit Buchungen, Feiertagen,
     * Sollstunden).
     */
    @GetMapping("/kalender")
    public ResponseEntity<Map<String, Object>> getKalender(
            @RequestParam Long mitarbeiterId,
            @RequestParam int jahr,
            @RequestParam int monat) {

        YearMonth yearMonth = YearMonth.of(jahr, monat);
        LocalDate ersterTag = yearMonth.atDay(1);
        LocalDate letzterTag = yearMonth.atEndOfMonth();

        // Feiertage laden
        List<Feiertag> feiertage = feiertagService.getFeiertageZwischen(ersterTag, letzterTag);
        Set<LocalDate> feiertagDaten = feiertage.stream()
                .map(Feiertag::getDatum)
                .collect(Collectors.toSet());


        // Buchungen laden (Zeitbuchungen = Arbeitszeit)
        LocalDateTime startDateTime = ersterTag.atStartOfDay();
        List<Zeitbuchung> buchungen = zeitbuchungRepository
                .findByMitarbeiterIdAndStartZeitAfter(mitarbeiterId, startDateTime);

        // Abwesenheiten laden (Urlaub, Krankheit, Fortbildung)
        List<Abwesenheit> abwesenheiten = abwesenheitRepository
                .findByMitarbeiterIdAndDatumBetween(mitarbeiterId, ersterTag, letzterTag);

        // Buchungen nach Tag gruppieren
        Map<LocalDate, List<Map<String, Object>>> buchungenProTag = new HashMap<>();
        for (Zeitbuchung b : buchungen) {
            if (b.getStartZeit() != null &&
                    !b.getStartZeit().toLocalDate().isBefore(ersterTag) &&
                    !b.getStartZeit().toLocalDate().isAfter(letzterTag)) {

                LocalDate tag = b.getStartZeit().toLocalDate();
                buchungenProTag.computeIfAbsent(tag, k -> new ArrayList<>())
                        .add(buchungToMap(b));
            }
        }

        Map<LocalDate, BigDecimal> abwesenheitsGutschriftJeTag = new HashMap<>();
        for (Abwesenheit a : abwesenheiten) {
            if (a.getTyp() != null && a.getTyp().zaehltInsIst() && a.getStunden() != null) {
                abwesenheitsGutschriftJeTag.merge(a.getDatum(), a.getStunden(), BigDecimal::add);
            }
        }

        // Abwesenheiten als virtuelle Buchungen hinzufügen
        for (Abwesenheit a : abwesenheiten) {
            Map<String, Object> abwesenheitBuchung = new LinkedHashMap<>();
            abwesenheitBuchung.put("id", -a.getId()); // Negative ID um von echten Buchungen zu unterscheiden
            abwesenheitBuchung.put("abwesenheitId", a.getId()); // Echte ID für das Löschen via /api/abwesenheit
            abwesenheitBuchung.put("projektId", null);
            abwesenheitBuchung.put("projektName", a.getTyp().name());
            abwesenheitBuchung.put("arbeitsgangId", null);
            abwesenheitBuchung.put("arbeitsgangName", "");
            abwesenheitBuchung.put("startZeit", "08:00:00");
            abwesenheitBuchung.put("endeZeit", null);
            abwesenheitBuchung.put("dauerMinuten", a.getStunden() != null
                    ? a.getStunden().multiply(new BigDecimal("60")).longValue()
                    : null);
            abwesenheitBuchung.put("dauerFormatiert", a.getStunden() != null
                    ? a.getStunden() + "h"
                    : null);
            abwesenheitBuchung.put("notiz", a.getNotiz());
            abwesenheitBuchung.put("typ", a.getTyp().name()); // URLAUB, KRANKHEIT, FORTBILDUNG

            buchungenProTag.computeIfAbsent(a.getDatum(), k -> new ArrayList<>())
                    .add(abwesenheitBuchung);
        }

        // Sollstunden und Feiertagsgutschrift fuer den GESAMTEN Monat einmal
        // laden statt pro Tag (Befund 2, Abschnitt 4): vorher zwei
        // TagesSollService-Aufrufe je Tag, jeder mit eigener Phasen-/
        // Feiertagsabfrage darunter - gemessen 249 statt 9 Repository-
        // Aufrufe fuer einen 31-Tage-Monat.
        Map<LocalDate, BigDecimal> sollStundenJeTag = tagesSollService.arbeitsSollJeTag(mitarbeiterId,
                ersterTag, letzterTag);
        Map<LocalDate, BigDecimal> feiertagsGutschriftJeTag = tagesSollService.feiertagsGutschriftJeTag(
                mitarbeiterId, ersterTag, letzterTag);

        // Tage aufbauen
        List<Map<String, Object>> tage = new ArrayList<>();
        for (LocalDate tag = ersterTag; !tag.isAfter(letzterTag); tag = tag.plusDays(1)) {
            final LocalDate currentTag = tag; // effectively final für Lambda
            Map<String, Object> tagData = new LinkedHashMap<>();
            tagData.put("datum", currentTag.toString());
            tagData.put("wochentag", currentTag.getDayOfWeek().getValue());
            tagData.put("istFeiertag", feiertagDaten.contains(currentTag));
            tagData.put("feiertagName", feiertage.stream()
                    .filter(f -> f.getDatum().equals(currentTag))
                    .findFirst()
                    .map(Feiertag::getBezeichnung)
                    .orElse(null));
            // TagesSollService (Task 3) kapselt die Sollstunden-Ermittlung inkl.
            // Feiertagsbehandlung und laufender Wiedereingliederung; arbeitsSollJeTag
            // liefert am vollen Feiertag 0, am halben die Haelfte des Tagessolls.
            tagData.put("sollStunden", sollStundenJeTag.get(currentTag));
            tagData.put("feiertagsStunden", feiertagsGutschriftJeTag.get(currentTag));
            tagData.put("buchungen", buchungenProTag.getOrDefault(currentTag, Collections.emptyList()));

            // Ist-Stunden berechnen (inkl. Feiertage als Arbeitszeit)
            BigDecimal istStunden = BigDecimal.ZERO;

            // Bugfix (Task 11, siehe Plan "Bewusste Verhaltensaenderungen" Punkt 1):
            // bisher wurden an JEDEM Feiertag die vollen Sollstunden als
            // Ist-Stunden gutgeschrieben, auch an einem halben Feiertag wie
            // Heiligabend. Das ergab +4h Phantom-Ueberstunden pro halbem Feiertag
            // und einen Widerspruch zur Monatsuebersicht (MonatsSaldoService:
            // Soll 8 / Gutschrift 4 -> der halbe Tag bleibt zu arbeiten, seit der
            // Fachentscheidung 12.10.2026). feiertagsGutschriftJeTag liefert an
            // halben Feiertagen die halbe Stundenzahl (und 0 an Nicht-Feiertagen).
            istStunden = istStunden.add(feiertagsGutschriftJeTag.get(currentTag));

            // Abwesenheiten mit Ist-Gutschrift (AbwesenheitsTyp.zaehltInsIst: ohne Zeitausgleich, wie MonatsSaldoService)
            istStunden = istStunden.add(abwesenheitsGutschriftJeTag.getOrDefault(currentTag, BigDecimal.ZERO));

            // Normale Buchungen dazuzählen (PAUSE und die virtuellen Abwesenheits-Einträge ausschließen)
            for (Map<String, Object> buchung : buchungenProTag.getOrDefault(currentTag, Collections.emptyList())) {
                Object typObj = buchung.get("typ");
                if (buchung.containsKey("abwesenheitId") || (typObj != null && "PAUSE".equals(typObj.toString()))) {
                    continue;
                }
                if (buchung.get("dauerMinuten") != null) {
                    istStunden = istStunden.add(
                            new BigDecimal((Long) buchung.get("dauerMinuten"))
                                    .divide(new BigDecimal("60"), 2, java.math.RoundingMode.HALF_UP));
                }
            }
            tagData.put("istStunden", istStunden);

            tage.add(tagData);
        }

        // Monatssummen: einzige Quelle ist der MonatsSaldo - derselbe Rechenweg,
        // den auch der Monatsabschluss verwendet. Vorher summierte der Controller
        // die Tageswerte selbst (Feiertagsgutschrift + Buchungen + Abwesenheiten)
        // und liess dabei die Zeitkonto-Korrekturen aus, waehrend
        // MonatsSaldo.getGesamtIst() sie mitzaehlt. Dadurch zeigte derselbe Monat
        // offen eine andere Differenz als festgeschrieben (Beispiel: -7,69 statt
        // -29,79 bei einer Korrektur ueber -22,10 h). berechneOhneSpeichern
        // liefert bei festgeschriebenen Monaten den festgehaltenen Stand und
        // rechnet sonst frisch - ohne Schreibzugriff aus einem GET heraus.
        MonatsSaldo monatsSaldo = monatsSaldoService.berechneOhneSpeichern(mitarbeiterId, jahr, monat);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jahr", jahr);
        result.put("monat", monat);
        result.put("mitarbeiterId", mitarbeiterId);
        result.put("tage", tage);
        result.put("sollStundenMonat", monatsSaldo.getSollStunden());
        result.put("istStundenMonat", monatsSaldo.getGesamtIst());
        result.put("korrekturStundenMonat", monatsSaldo.getKorrekturStunden());
        result.put("festgeschrieben", Boolean.TRUE.equals(monatsSaldo.getFestgeschrieben()));
        result.put("differenz", monatsSaldo.getDifferenz());
        result.put("feiertage", feiertage.stream()
                .map(f -> Map.of("datum", f.getDatum().toString(), "bezeichnung", f.getBezeichnung()))
                .collect(Collectors.toList()));

        return ResponseEntity.ok(result);
    }

    // ==================== Feiertage ====================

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
        List<Feiertag> feiertage = feiertagService.getFeiertageZwischen(vonDatum, bisDatum);

        List<Map<String, String>> result = feiertage.stream()
                .map(f -> Map.of(
                        "datum", f.getDatum().toString(),
                        "bezeichnung", f.getBezeichnung(),
                        "halbTag", String.valueOf(f.isHalbTag())))
                .collect(Collectors.toList());

        return ResponseEntity.ok(result);
    }

    /** Lädt die gesetzlichen Feiertage neu; eigene Feiertage und Anpassungen bleiben. */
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

    /** Eigenen Feiertag anlegen (nur Admin, siehe SecurityConfig). */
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

    // ==================== Zeitkonten ====================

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

    // ==================== Auswertungen ====================

    /**
     * Gibt eine Projektauswertung zurück (gruppiert nach
     * Tätigkeiten/Arbeitsgängen).
     */
    @GetMapping("/auswertung/projekt/{projektId}/pdf")
    public ResponseEntity<org.springframework.core.io.Resource> getProjektAuswertungPdf(
            @PathVariable Long projektId,
            @RequestParam(required = false) LocalDate von,
            @RequestParam(required = false) LocalDate bis,
            @RequestParam(required = false) Long mitarbeiterId,
            @RequestParam(required = false, defaultValue = "datum") String sortField,
            @RequestParam(required = false, defaultValue = "asc") String sortDir,
            @RequestParam(required = false, defaultValue = "arbeitsgang") String groupBy) {

        java.nio.file.Path pdfPath = projektAuswertungPdfService.generatePdf(projektId, von, bis, mitarbeiterId, sortField, sortDir, groupBy);

        try {
            org.springframework.core.io.UrlResource resource = new org.springframework.core.io.UrlResource(
                    pdfPath.toUri());
            return ResponseEntity.ok()
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                            "inline; filename=\"Regiebericht.pdf\"")
                    .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                    .body(resource);
        } catch (java.net.MalformedURLException e) {
            throw new RuntimeException("Error loading PDF", e);
        }
    }

    @GetMapping("/auswertung/projekt/{projektId}")
    public ResponseEntity<Map<String, Object>> getProjektAuswertung(
            @PathVariable Long projektId,
            @RequestParam(required = false) LocalDate von,
            @RequestParam(required = false) LocalDate bis,
            @RequestParam(required = false) Long mitarbeiterId) {

        // Alle Buchungen für das Projekt aus ZeitbuchungRepository
        List<Zeitbuchung> alleBuchungen = zeitbuchungRepository.findByProjektId(projektId).stream()
                .filter(b -> mitarbeiterId == null
                        || (b.getMitarbeiter() != null && mitarbeiterId.equals(b.getMitarbeiter().getId())))
                .filter(b -> {
                    if (von == null && bis == null)
                        return true;
                    LocalDate buchungsDatum = b.getStartZeit() != null ? b.getStartZeit().toLocalDate() : null;
                    if (buchungsDatum == null)
                        return false;
                    if (von != null && buchungsDatum.isBefore(von))
                        return false;
                    if (bis != null && buchungsDatum.isAfter(bis))
                        return false;
                    return true;
                })
                .collect(Collectors.toList());

        // Nach Arbeitsgang gruppieren
        Map<String, List<Zeitbuchung>> nachArbeitsgang = alleBuchungen.stream()
                .collect(Collectors.groupingBy(b -> b.getArbeitsgangStundensatz() != null
                        && b.getArbeitsgangStundensatz().getArbeitsgang() != null
                                ? b.getArbeitsgangStundensatz().getArbeitsgang().getBeschreibung()
                                : "Nicht zugeordnet"));

        List<Map<String, Object>> taetigkeiten = new ArrayList<>();
        BigDecimal gesamtStunden = BigDecimal.ZERO;

        for (Map.Entry<String, List<Zeitbuchung>> entry : nachArbeitsgang.entrySet()) {
            long gesamtMinuten = 0;
            List<Map<String, Object>> einzelBuchungen = new ArrayList<>();

            // Sort bookings by date/time
            List<Zeitbuchung> sortedBookings = new ArrayList<>(entry.getValue());
            sortedBookings.sort(Comparator.comparing(Zeitbuchung::getStartZeit));

            for (Zeitbuchung b : sortedBookings) {
                if (b.getStartZeit() != null && b.getEndeZeit() != null) {
                    gesamtMinuten += java.time.Duration.between(b.getStartZeit(), b.getEndeZeit()).toMinutes();
                }
                einzelBuchungen.add(buchungToMap(b));
            }

            BigDecimal stunden = new BigDecimal(gesamtMinuten)
                    .divide(new BigDecimal("60"), 2, java.math.RoundingMode.HALF_UP);
            gesamtStunden = gesamtStunden.add(stunden);

            Map<String, Object> taetigkeit = new LinkedHashMap<>();
            taetigkeit.put("arbeitsgang", entry.getKey());
            taetigkeit.put("anzahlBuchungen", entry.getValue().size());
            taetigkeit.put("gesamtMinuten", gesamtMinuten);
            taetigkeit.put("gesamtStunden", stunden);
            taetigkeit.put("buchungen", einzelBuchungen);
            taetigkeiten.add(taetigkeit);
        }

        // Nach Stunden sortieren (absteigend)
        taetigkeiten.sort((a, b) -> ((BigDecimal) b.get("gesamtStunden"))
                .compareTo((BigDecimal) a.get("gesamtStunden")));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("projektId", projektId);
        if (!alleBuchungen.isEmpty()) {
            result.put("projektName", alleBuchungen.getFirst().getProjekt().getBauvorhaben());
            result.put("kunde", alleBuchungen.getFirst().getProjekt().getKunde());
            result.put("auftragsnummer", alleBuchungen.getFirst().getProjekt().getAuftragsnummer());
        }

        result.put("von", von);
        result.put("bis", bis);
        result.put("taetigkeiten", taetigkeiten);
        result.put("gesamtStunden", gesamtStunden);
        result.put("anzahlBuchungen", alleBuchungen.size());

        return ResponseEntity.ok(result);
    }

    // ==================== Hilfsmethoden ====================

    private Map<String, Object> buchungToMap(Zeitbuchung b) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", b.getId());

        // Projekt kann für PAUSE-Buchungen null sein
        if (b.getProjekt() != null) {
            map.put("projektId", b.getProjekt().getId());
            map.put("projektName", b.getProjekt().getBauvorhaben());
        } else {
            map.put("projektId", null);
            map.put("projektName", b.getTyp() == BuchungsTyp.PAUSE ? "Pause" : null);
        }

        map.put("arbeitsgangId", b.getArbeitsgangStundensatz() != null &&
                b.getArbeitsgangStundensatz().getArbeitsgang() != null
                        ? b.getArbeitsgangStundensatz().getArbeitsgang().getId()
                        : (b.getArbeitsgang() != null ? b.getArbeitsgang().getId() : null));
        map.put("arbeitsgangName", b.getArbeitsgangStundensatz() != null &&
                b.getArbeitsgangStundensatz().getArbeitsgang() != null
                        ? b.getArbeitsgangStundensatz().getArbeitsgang().getBeschreibung()
                        : (b.getArbeitsgang() != null ? b.getArbeitsgang().getBeschreibung() : null));

        // Produktkategorie
        if (b.getProjektProduktkategorie() != null && b.getProjektProduktkategorie().getProduktkategorie() != null) {
            org.example.kalkulationsprogramm.domain.Produktkategorie kat = b.getProjektProduktkategorie().getProduktkategorie();
            map.put("produktkategorieId", kat.getId());
            map.put("produktkategorieName", kat.getBezeichnung());
            map.put("produktkategoriePfad", buildKategoriePfad(kat));
        } else {
            map.put("produktkategorieId", null);
            map.put("produktkategorieName", null);
            map.put("produktkategoriePfad", null);
        }

        // Mitarbeiter Name + Qualifikation
        if (b.getMitarbeiter() != null) {
            map.put("mitarbeiterName", b.getMitarbeiter().getVorname() + " " + b.getMitarbeiter().getNachname());
            map.put("qualifikationName", b.getMitarbeiter().getQualifikation() != null
                    ? b.getMitarbeiter().getQualifikation().getBezeichnung() : null);
        } else {
            map.put("mitarbeiterName", "Unbekannt");
            map.put("qualifikationName", null);
        }

        // Return TIME ONLY (HH:mm) for frontend 'time' inputs
        map.put("startZeit",
                b.getStartZeit() != null ? b.getStartZeit().toLocalTime().toString().substring(0, 5) : null);
        map.put("endeZeit", b.getEndeZeit() != null ? b.getEndeZeit().toLocalTime().toString().substring(0, 5) : null);
        // Also return full datetime for reference
        map.put("startDateTime", b.getStartZeit() != null ? b.getStartZeit().toString() : null);
        map.put("endeDateTime", b.getEndeZeit() != null ? b.getEndeZeit().toString() : null);
        map.put("notiz", b.getNotiz());

        // Dauer berechnen
        if (b.getStartZeit() != null && b.getEndeZeit() != null) {
            long minuten = java.time.Duration.between(b.getStartZeit(), b.getEndeZeit()).toMinutes();
            map.put("dauerMinuten", minuten);
            map.put("dauerFormatiert", "%d:%02d".formatted(minuten / 60, minuten % 60));
        } else {
            map.put("dauerMinuten", null);
            map.put("dauerFormatiert", null);
        }

        // Buchungstyp (ARBEIT oder PAUSE)
        map.put("typ", b.getTyp() != null ? b.getTyp().name() : "ARBEIT");

        return map;
    }

    private String buildKategoriePfad(org.example.kalkulationsprogramm.domain.Produktkategorie kategorie) {
        if (kategorie == null) return null;
        java.util.Deque<String> parts = new java.util.ArrayDeque<>();
        org.example.kalkulationsprogramm.domain.Produktkategorie current = kategorie;
        while (current != null) {
            parts.addFirst(current.getBezeichnung());
            current = current.getUebergeordneteKategorie();
        }
        return String.join("/", parts);
    }

    // ==================== MonatsSaldo Cache ====================

    /**
     * Befüllt den MonatsSaldo-Cache für alle aktiven Mitarbeiter.
     * Kann manuell aufgerufen werden um den Cache nachträglich zu füllen (nur Admin,
     * siehe {@code SecurityConfig.ADMIN_MASSENLAEUFE}).
     * POST /api/zeitverwaltung/saldo-cache/warmup
     */
    @PostMapping("/saldo-cache/warmup")
    public ResponseEntity<Map<String, Object>> warmupSaldoCache() {
        long start = System.currentTimeMillis();
        monatsSaldoWarmupService.warmupCache();
        long dauer = System.currentTimeMillis() - start;

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("status", "ok");
        result.put("message", "MonatsSaldo-Cache wurde erfolgreich befüllt");
        result.put("dauerMs", dauer);
        return ResponseEntity.ok(result);
    }
}
