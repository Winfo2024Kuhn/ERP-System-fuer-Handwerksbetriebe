package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.LohnabrechnungDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.LohnabrechnungFassungDto;
import org.example.kalkulationsprogramm.dto.LohnabrechnungVorschlagDto;
import org.example.kalkulationsprogramm.service.LohnabrechnungService;
import org.example.kalkulationsprogramm.service.LohnabrechnungService.PdfDatei;
import org.example.kalkulationsprogramm.service.lohn.KeinLohnVermerk;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungBearbeiten;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungFassungen;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungNachtrag;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungVorschlag;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Optional;

/**
 * REST Controller für Lohnabrechnungen. Ansehen dürfen sie nur Admins, die Geschäftsführung und
 * Abteilungen mit „Löhne sehen“ ({@link LohnZugriff}, in der SecurityConfig), außer {@code GET /berechtigung}.
 * Ändern dürfen sie nur Admins ({@link NurAdminAmPc}), dazu zählt auch der KI-Vorschlag fürs Nachtragen.
 */
@RestController
@RequestMapping("/api/lohnabrechnungen")
@RequiredArgsConstructor
public class LohnabrechnungController {

    static final String NUR_ADMINS = "Lohnabrechnungen ändern nur Admins. Bitte melde dich bei einem Admin.";

    private final LohnabrechnungService lohnabrechnungService;
    private final LohnabrechnungNachtrag lohnabrechnungNachtrag;
    private final LohnabrechnungBearbeiten lohnabrechnungBearbeiten;
    private final LohnabrechnungFassungen lohnabrechnungFassungen;
    private final LohnabrechnungVorschlag lohnabrechnungVorschlag;
    private final KeinLohnVermerk keinLohnVermerk;
    private final LohnZugriff lohnZugriff;

    /** Antwort auf „Darf ich Lohndaten sehen?“. */
    public record LohnBerechtigung(boolean darfLohnSehen) {
    }

    /** Monat eines Mitarbeiters für den Vermerk „Kein Lohn in diesem Monat“. */
    public record KeinLohnAnfrage(Long mitarbeiterId, Integer jahr, Integer monat) {
    }

    /**
     * Darf der Angemeldete Lohndaten sehen ({@link LohnZugriff})? Für jeden Angemeldeten,
     * nie 403 – die Oberfläche blendet damit Lohn-Bereiche ein oder aus.
     */
    @GetMapping("/berechtigung")
    public LohnBerechtigung berechtigung(Authentication authentication) {
        return new LohnBerechtigung(lohnZugriff.darfLohnSehen(authentication));
    }

    /**
     * Lohn von Hand nachtragen (multipart/form-data). Pflichtfelder prüft der Service, damit die
     * Meldungen in Handwerker-Sprache kommen. Mit {@code seiten} (z. B. {@code "3-4"}) werden aus einer
     * Sammel-PDF nur diese Seiten abgelegt. 201 mit der Abrechnung, 400/404/409 mit {@code message}.
     */
    @NurAdminAmPc(NUR_ADMINS)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LohnabrechnungDto> nachtragen(
            @RequestParam(required = false) Long mitarbeiterId,
            @RequestParam(required = false) Integer jahr,
            @RequestParam(required = false) Integer monat,
            @RequestParam(required = false) BigDecimal bruttolohn,
            @RequestPart(name = "datei", required = false) MultipartFile datei,
            @RequestParam(required = false) String seiten) {
        LohnabrechnungDto dto = lohnabrechnungNachtrag.nachtragen(mitarbeiterId, jahr, monat, bruttolohn, datei,
                seiten);
        return ResponseEntity.created(URI.create("/api/lohnabrechnungen/" + dto.getId())).body(dto);
    }

    /**
     * Vorschlag der KI aus einer (Sammel-)PDF: Seiten und Bruttolohn einer Person (multipart/form-data).
     * Speichert nichts. 200 auch ohne KI oder bei KI-Fehlern (dann mit {@code hinweis}); 400/404 mit
     * {@code message}.
     */
    @NurAdminAmPc(NUR_ADMINS)
    @PostMapping(value = "/vorschlag", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LohnabrechnungVorschlagDto vorschlag(
            @RequestPart(name = "datei", required = false) MultipartFile datei,
            @RequestParam(required = false) Long mitarbeiterId,
            @RequestParam(required = false) Integer jahr,
            @RequestParam(required = false) Integer monat) {
        return lohnabrechnungVorschlag.vorschlag(datei, mitarbeiterId, jahr, monat);
    }

    /**
     * Bruttolohn und PDF einer Lohnabrechnung korrigieren (multipart/form-data); Mitarbeiter, Monat, Jahr
     * und Herkunft bleiben. Ohne {@code datei} bleibt die PDF. Der bisherige Stand wird als Fassung
     * gesichert (mit dem angemeldeten Benutzer), nichts wird gelöscht. 200 mit der Abrechnung, 400/404 mit
     * {@code message}.
     */
    @NurAdminAmPc(NUR_ADMINS)
    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LohnabrechnungDto bearbeiten(
            @PathVariable Long id,
            @RequestParam(required = false) BigDecimal bruttolohn,
            @RequestPart(name = "datei", required = false) MultipartFile datei,
            @RequestParam(required = false) String seiten,
            Authentication authentication) {
        return lohnabrechnungBearbeiten.bearbeiten(id, bruttolohn, datei, seiten,
                FrontendUserPrincipal.anzeigenameAus(authentication));
    }

    /** Frühere Fassungen einer Lohnabrechnung, die neueste zuerst. 404 bei unbekannter Abrechnung. */
    @GetMapping("/{id}/fassungen")
    public List<LohnabrechnungFassungDto> fassungen(@PathVariable Long id) {
        return lohnabrechnungFassungen.liste(id);
    }

    /** PDF einer früheren Fassung (inline). 404, wenn es die Fassung oder ihre Datei nicht gibt. */
    @GetMapping("/fassungen/{fassungId}/download")
    public ResponseEntity<Resource> fassungHerunterladen(@PathVariable Long fassungId) {
        return pdfAntwort(lohnabrechnungFassungen.pdf(fassungId));
    }

    /** Vermerk „Kein Lohn in diesem Monat“ setzen (idempotent). */
    @NurAdminAmPc(NUR_ADMINS)
    @PutMapping("/kein-lohn")
    public ResponseEntity<Void> keinLohnSetzen(@RequestBody KeinLohnAnfrage anfrage) {
        keinLohnVermerk.setzen(anfrage.mitarbeiterId(), anfrage.jahr(), anfrage.monat());
        return ResponseEntity.noContent().build();
    }

    /** Vermerk „Kein Lohn in diesem Monat“ entfernen (idempotent). */
    @NurAdminAmPc(NUR_ADMINS)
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
     * Liste „Lohnabrechnungen im System“: Jahr, optional Monat und Steuerberater, seitenweise
     * ({@code seite} ab 0, {@code groesse} Standard 25, höchstens 100).
     */
    @GetMapping("/suche")
    public ResponseEntity<Seite<LohnabrechnungDto>> suche(@RequestParam int jahr,
            @RequestParam(required = false) Integer monat,
            @RequestParam(required = false) Long steuerberaterId,
            @RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "25") int groesse) {
        return ResponseEntity.ok(lohnabrechnungService.suche(jahr, monat, steuerberaterId, seite, groesse));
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
        return pdfAntwort(lohnabrechnungService.findPdf(id));
    }

    /** PDF inline mit Dateinamen (RFC 6266, auch mit Umlauten), ohne Zwischenspeicher; 404 ohne Datei. */
    private static ResponseEntity<Resource> pdfAntwort(Optional<PdfDatei> pdf) {
        return pdf.map(p -> PdfInlineAntwort.aus(p.pfad(), p.anzeigeName()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Löscht eine Lohnabrechnung.
     */
    @NurAdminAmPc(NUR_ADMINS)
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        lohnabrechnungService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
