package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.example.kalkulationsprogramm.dto.SachkontoDto;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.BelegeKasseExportPdfService;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST-Endpoints für Sachkonten und den Monatsexport.
 *
 * Zugriff: Mitarbeiter benötigt die bestehende BELEG-Sehen-Berechtigung
 * (verwaltet unter Administration → Lieferanten-Dokumentenrechte).
 */
@Slf4j
@RestController
@RequestMapping("/api/buchhaltung")
@RequiredArgsConstructor
public class SachkontoController {

    private final SachkontoRepository sachkontoRepository;
    private final BelegZugriff belegZugriff;
    private final BelegeKasseExportPdfService belegeKasseExportPdfService;

    private Mitarbeiter resolveCaller(String token, Authentication auth) {
        return belegZugriff.aufrufer(token, auth);
    }

    @GetMapping("/sachkonten")
    public ResponseEntity<List<SachkontoDto.Response>> list(
            @RequestParam(value = "nurAktive", defaultValue = "true") boolean nurAktive,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = resolveCaller(token, auth);
        if (caller == null || !belegZugriff.darfSehen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        List<Sachkonto> konten = nurAktive
                ? sachkontoRepository.findByAktivTrueOrderBySortierungAscBezeichnungAsc()
                : sachkontoRepository.findAllByOrderBySortierungAscBezeichnungAsc();
        return ResponseEntity.ok(konten.stream().map(SachkontoController::toDto).toList());
    }

    @PostMapping("/sachkonten")
    @Transactional
    public ResponseEntity<?> create(@RequestBody SachkontoDto.UpsertRequest req, Authentication auth) {
        Mitarbeiter caller = resolveCaller(null, auth);
        // Anlegen veraendert den Kontenrahmen (GoBD-relevant) — nur Validatoren (darfScannen),
        // nicht read-only Konten.
        if (caller == null || !belegZugriff.darfScannen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (req.getBezeichnung() == null || req.getBezeichnung().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Bezeichnung fehlt"));
        }
        Sachkonto sk = new Sachkonto();
        applyUpsert(sk, req);
        sachkontoRepository.save(sk);
        return ResponseEntity.ok(toDto(sk));
    }

    @PutMapping("/sachkonten/{id}")
    @Transactional
    public ResponseEntity<?> update(@PathVariable Long id,
                                    @RequestBody SachkontoDto.UpsertRequest req,
                                    Authentication auth) {
        Mitarbeiter caller = resolveCaller(null, auth);
        // Umbenennen/Deaktivieren veraendert die Auswertungen rueckwirkend — siehe create().
        if (caller == null || !belegZugriff.darfScannen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        Sachkonto sk = sachkontoRepository.findById(id).orElse(null);
        if (sk == null) return ResponseEntity.notFound().build();
        applyUpsert(sk, req);
        sachkontoRepository.save(sk);
        return ResponseEntity.ok(toDto(sk));
    }

    /**
     * Monatsexport für den Steuerberater: ein PDF mit allen validierten Belegen
     * eines Kalendermonats inklusive Sachkonto-Auswertung. Wird zusammen mit dem
     * Ordner der hochgeladenen Belegfotos übergeben.
     */
    @GetMapping("/auswertung/monat/pdf")
    public ResponseEntity<?> auswertungMonatPdf(
            @RequestParam("jahr") int jahr,
            @RequestParam("monat") int monat,
            @RequestParam(value = "token", required = false) String token,
            Authentication auth) {
        Mitarbeiter caller = resolveCaller(token, auth);
        if (caller == null || !belegZugriff.darfSehen(caller)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (monat < 1 || monat > 12 || jahr < 2000 || jahr > 2999) {
            return ResponseEntity.badRequest().body(Map.of("message", "Ungültiger Monat oder Jahr"));
        }
        try {
            // Ersteller mitgeben: ein Ausdruck ohne "erstellt am/von" laesst
            // sich spaeter keinem Datenstand mehr zuordnen.
            java.nio.file.Path pdfPath = belegeKasseExportPdfService.generatePdf(jahr, monat, caller, true);
            UrlResource resource = new UrlResource(pdfPath.toUri());
            String filename = String.format("Belege-Kasse-%04d-%02d.pdf", jahr, monat);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(resource);
        } catch (Exception e) {
            log.error("Belege-Monatsexport fehlgeschlagen", e);
            return ResponseEntity.internalServerError().body(Map.of("message", "PDF-Erzeugung fehlgeschlagen"));
        }
    }

    // ===================== Helpers =====================

    private static void applyUpsert(Sachkonto sk, SachkontoDto.UpsertRequest req) {
        if (req.getNummer() != null) sk.setNummer(req.getNummer().isBlank() ? null : req.getNummer().trim());
        if (req.getBezeichnung() != null) sk.setBezeichnung(req.getBezeichnung().trim());
        if (req.getKontoTyp() != null) {
            try { sk.setKontoTyp(SachkontoTyp.valueOf(req.getKontoTyp())); }
            catch (IllegalArgumentException ignored) { /* belassen */ }
        }
        if (req.getBeschreibung() != null) sk.setBeschreibung(req.getBeschreibung());
        if (req.getAktiv() != null) sk.setAktiv(req.getAktiv());
        if (req.getSortierung() != null) sk.setSortierung(req.getSortierung());
    }

    private static SachkontoDto.Response toDto(Sachkonto sk) {
        return SachkontoDto.Response.builder()
                .id(sk.getId())
                .nummer(sk.getNummer())
                .bezeichnung(sk.getBezeichnung())
                .kontoTyp(sk.getKontoTyp() != null ? sk.getKontoTyp().name() : null)
                .beschreibung(sk.getBeschreibung())
                .aktiv(sk.isAktiv())
                .sortierung(sk.getSortierung())
                .build();
    }
}
