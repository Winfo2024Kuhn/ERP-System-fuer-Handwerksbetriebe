package org.example.kalkulationsprogramm.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.SperrbarerTyp;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.dto.LieferantGeschaeftsdatenAenderung;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.EmailAttachmentProcessingService;
import org.example.kalkulationsprogramm.service.DokumentAnalyseService;
import org.example.kalkulationsprogramm.service.DokumentBetragsvorzeichen;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantGeschaeftsdatenUebernahme;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.dokumentanalyse.AngabenSperre;
import org.example.kalkulationsprogramm.service.dokumentanalyse.BelegVerknuepfung;
import org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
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
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api/lieferant-dokumente")
@RequiredArgsConstructor
@Slf4j
public class LieferantDokumentController {

    private final LieferantDokumentRepository dokumentRepository;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    private final LieferantDokumentService dokumentService;
    private final LieferantDokumentZugriffService zugriffService;
    private final DokumentAnalyseService analyseService;
    private final BelegVerknuepfung verknuepfung;
    private final EmailRepository emailRepository;
    private final EmailAttachmentProcessingService emailAttachmentProcessingService;
    private final DatensatzLockService dokumentLockService;
    private final LieferantDokumentDateiService dokumentDateiService;
    private final FreigegebeneRechnungSperre freigabeSperre;
    private final WareneingangSchutz wareneingang;
    private final AngabenSperre angabenSperre;

    private FrontendUserPrincipal principal(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            return null;
        }
        if (authentication.getPrincipal() instanceof FrontendUserPrincipal p) {
            return p;
        }
        return null;
    }

    /**
     * Aktualisiert ein Lieferanten-Dokument und dessen Geschäftsdaten.
     * Speichern setzt voraus, dass der Caller das Soft-Lock haelt — sonst
     * 409 Conflict, damit nicht zwei Bueromitarbeiter parallel an derselben
     * Eingangsrechnung arbeiten. Schreibt gerade das Auslesen am Dokument, wartet
     * das Speichern kurz darauf; dauert es zu lange, ebenfalls 409. Rechnungsdaten einer freigegebenen Rechnung: siehe
     * {@link FreigegebeneRechnungSperre} (403).
     */
    @PutMapping("/{dokumentId}")
    @Transactional
    public ResponseEntity<LieferantDokumentDto.Response> updateDokument(
            @PathVariable Long dokumentId,
            @RequestBody UpdateDokumentRequest request,
            Authentication authentication) {

        FrontendUserPrincipal principal = principal(authentication);
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!dokumentLockService.isHeldBy(SperrbarerTyp.EINGANG, dokumentId, principal.getId())) {
            // Ohne Body, der Typ der Antwort ist <Response>. Das Frontend sperrt „Speichern“ schon selbst.
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        var dokument = dokumentRepository.findById(dokumentId).orElse(null);
        // Bearbeiten darf nur, wer den Dokumenttyp laut Abteilungsrechten auch sehen darf.
        Set<LieferantDokumentTyp> sichtbar = zugriffService.sichtbareTypen(null, authentication)
                .orElseGet(() -> EnumSet.noneOf(LieferantDokumentTyp.class));
        if (dokument == null || !sichtbar.contains(dokument.getTyp())) {
            return ResponseEntity.notFound().build();
        }

        // Schreibt gerade das Auslesen an diesem Beleg, erst dessen Ergebnis abwarten: Die Eingabe von Hand gilt.
        try {
            angabenSperre.sperreUndLadeNeu(dokument);
        } catch (PessimisticLockingFailureException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Das Dokument wird gerade ausgelesen. Bitte versuch es gleich noch einmal.", e);
        }
        // Das Auslesen kann die Art gerade geändert haben.
        if (!sichtbar.contains(dokument.getTyp())) {
            return ResponseEntity.notFound().build();
        }
        LieferantDokumentTyp typVorher = dokument.getTyp();
        List<Object> kettenMerkmaleVorher = kettenMerkmale(dokument);
        var standVorher = freigabeSperre.merke(dokument);

        // Dokumenttyp aktualisieren – nie auf einen Typ, den der Aufrufer selbst nicht sehen darf
        if (request.typ != null) {
            try {
                LieferantDokumentTyp neuerTyp = LieferantDokumentTyp.valueOf(request.typ);
                if (!sichtbar.contains(neuerTyp)) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
                }
                wareneingang.pruefeArtwechsel(dokument, neuerTyp);
                dokument.setTyp(neuerTyp);
            } catch (IllegalArgumentException ignored) {
                // Ungültiger Typ - ignorieren
            }
        }

        // Geschäftsdaten aktualisieren oder erstellen
        LieferantGeschaeftsdokument gd = dokument.getGeschaeftsdaten();
        if (gd == null) {
            gd = new LieferantGeschaeftsdokument();
            gd.setDokument(dokument);
            gd.setAnalysiertAm(LocalDateTime.now());
            dokument.setGeschaeftsdaten(gd);
        }

        if (request.geschaeftsdaten != null) {
            // Prüft Datum und Textlängen (sonst 400) und übernimmt die Felder
            LieferantGeschaeftsdatenUebernahme.uebernimm(request.geschaeftsdaten, gd, LocalDate.now());
        }
        DokumentBetragsvorzeichen.nachArtwechsel(dokument, typVorher);

        freigabeSperre.pruefeAenderung(standVorher, dokument, null, authentication);

        // Speichern
        geschaeftsdokumentRepository.save(gd);
        dokumentRepository.save(dokument);

        // Von Hand korrigierte Nummern/Typen sofort für die Dokumentenkette nutzen –
        // sonst hinge ein Zeugnis erst nach dem nächsten "Neu verknüpfen" am Lieferschein.
        // Neue Verknüpfungen schreibt die Transaktion beim Abschluss mit.
        if (!kettenMerkmaleVorher.equals(kettenMerkmale(dokument))) {
            try {
                verknuepfung.performRelink(dokument);
            } catch (RuntimeException e) {
                // Die Korrektur des Nutzers bleibt gespeichert; "Neu verknüpfen" holt es nach.
                log.warn("[Relink] Dokument {} nach Bearbeitung nicht neu verknüpft: {}",
                        dokumentId, e.getClass().getSimpleName());
            }
        }

        // Als DTO zurückgeben – Verknüpfungen nicht sichtbarer Typen entfallen
        return zugriffService.beschraenkeDokument(dokumentService.getDokumentById(dokumentId), sichtbar)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Felder, nach denen der Abgleich Dokumentenketten bildet. Ändert sich keines
     * (z. B. nur "bezahlt" angehakt), bleibt die Kette unangetastet.
     */
    private static List<Object> kettenMerkmale(LieferantDokument dokument) {
        LieferantGeschaeftsdokument gd = dokument.getGeschaeftsdaten();
        return java.util.Arrays.asList(dokument.getTyp(),
                gd != null ? gd.getDokumentNummer() : null,
                gd != null ? gd.getBestellnummer() : null,
                gd != null ? gd.getReferenzNummer() : null,
                gd != null ? gd.getDokumentDatum() : null);
    }

    /**
     * Request-DTO für Dokument-Update.
     */
    public static class UpdateDokumentRequest {
        public String typ;
        public LieferantGeschaeftsdatenAenderung geschaeftsdaten;
    }


    // ==================== RE-ANALYSE ENDPOINTS ====================

    /**
     * Re-analysiert alle Dokumente eines Lieferanten.
     * Nützlich, um nach Verbesserungen am Extractor/KI alle Dokumente neu zu
     * verarbeiten. Freigegebene Rechnungen überspringt der Lauf, wenn der Aufrufer nicht
     * genehmigen darf ({@link FreigegebeneRechnungSperre}).
     */
    @PostMapping("/lieferant/{lieferantId}/reanalyze")
    public ResponseEntity<Map<String, Object>> reanalyzeByLieferant(@PathVariable Long lieferantId,
            Authentication authentication) {
        log.info("Starte Re-Analyse aller Dokumente für Lieferant {}", lieferantId);

        // Nur IDs laden um Session-Konflikte zu vermeiden
        List<LieferantDokument> alle = dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(lieferantId);
        List<Long> dokumentIds = alle.stream()
                .filter(d -> !freigabeSperre.istGesperrt(d, null, authentication))
                .map(LieferantDokument::getId)
                .toList();

        int erfolgreich = 0;
        int fehlgeschlagen = 0;

        for (int i = 0; i < dokumentIds.size(); i++) {
            Long dokumentId = dokumentIds.get(i);
            try {
                log.info("Re-Analyse Dokument {}/{} (ID: {}) für Lieferant {}",
                        i + 1, dokumentIds.size(), dokumentId, lieferantId);
                // Jedes Dokument einzeln analysieren (in eigener Transaktion via Service)
                var result = analyseService.reanalysiereDokumentById(dokumentId);
                if (result != null) {
                    erfolgreich++;
                    log.info("Re-Analyse erfolgreich für Dokument {}: {}", dokumentId, result.getDokumentNummer());
                } else {
                    fehlgeschlagen++;
                    log.warn("Re-Analyse ohne Ergebnis für Dokument {}", dokumentId);
                }
            } catch (Exception e) {
                fehlgeschlagen++;
                log.error("Re-Analyse fehlgeschlagen für Dokument {}: {}", dokumentId, e.getMessage());
            }
        }

        log.info("Re-Analyse abgeschlossen für Lieferant {}: {} erfolgreich, {} fehlgeschlagen",
                lieferantId, erfolgreich, fehlgeschlagen);

        return ResponseEntity.ok(Map.of(
                "lieferantId", lieferantId,
                "gesamt", alle.size(),
                "erfolgreich", erfolgreich,
                "fehlgeschlagen", fehlgeschlagen,
                "uebersprungen", alle.size() - dokumentIds.size()));
    }

    /**
     * Lädt ein einzelnes Lieferanten-Dokument (inkl. Geschäftsdaten und Verknüpfungen).
     * Wird vom Eingangsrechnungs-Editor in den Offenen Posten genutzt, um das gleiche
     * Bearbeitungs-Modal wie auf der Lieferanten-Seite zu öffnen.
     */
    @GetMapping("/{dokumentId}")
    @Transactional(readOnly = true)
    public ResponseEntity<LieferantDokumentDto.Response> getDokument(@PathVariable Long dokumentId,
            @RequestParam(value = "token", required = false) String token,
            Authentication authentication) {
        // Nur Dokumenttypen, die der Aufrufer laut Abteilungsrechten sehen darf (Admin: alle).
        // Nicht sichtbare Dokumente antworten 404, damit ihre Existenz nicht verraten wird.
        var sichtbareTypen = zugriffService.sichtbareTypen(token, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return zugriffService
                .beschraenkeDokument(dokumentService.getDokumentById(dokumentId), sichtbareTypen.get())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Re-analysiert ein einzelnes Dokument. Eine freigegebene Rechnung nur mit dem Recht
     * „Rechnungen genehmigen“, sonst 403 ({@link FreigegebeneRechnungSperre}).
     */
    @PostMapping("/{dokumentId}/reanalyze")
    public ResponseEntity<LieferantDokumentDto.Response> reanalyzeDokument(@PathVariable Long dokumentId,
            @RequestParam(value = "token", required = false) String token,
            Authentication authentication) {
        log.info("Starte Re-Analyse für Dokument {}", dokumentId);

        var sichtbareTypen = zugriffService.sichtbareTypen(token, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        var dokument = dokumentRepository.findById(dokumentId).orElse(null);
        if (dokument == null || !sichtbareTypen.get().contains(dokument.getTyp())) {
            return ResponseEntity.notFound().build();
        }
        freigabeSperre.pruefeAustausch(dokument, token, authentication);

        try {
            var result = analyseService.analysiereDokument(dokument);
            if (result != null) {
                log.info("Re-Analyse erfolgreich für Dokument {}: {}", dokumentId, result.getDokumentNummer());
            } else {
                log.warn("Re-Analyse ohne Ergebnis für Dokument {}", dokumentId);
            }
            // Die Analyse kann den Typ ändern; Antwort deshalb erneut gegen die Rechte prüfen
            return zugriffService.beschraenkeDokument(dokumentService.getDokumentById(dokumentId),
                    sichtbareTypen.get())
                    .map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (Exception e) {
            log.error("Re-Analyse fehlgeschlagen für Dokument {}: {}", dokumentId, e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Admin-Backfill (ohne Button): ergänzt fehlende Verknüpfungen in den
     * Dokumentenketten aller Lieferanten. Bestehende Verknüpfungen bleiben erhalten.
     * Nur für Admins (siehe SecurityConfig).
     *
     * @return Anzahl neu entstandener Verknüpfungen
     */
    @PostMapping("/relink-all")
    public ResponseEntity<Map<String, Object>> relinkAlleDokumente() {
        log.info("Starte Backfill der Dokumentenketten für alle Lieferanten...");
        
        try {
            int verknuepft = verknuepfung.relinkAlleDokumente();
            
            return ResponseEntity.ok(Map.of(
                    "message", "Fehlende Verknüpfungen ergänzt",
                    "neuVerknuepft", verknuepft));
        } catch (Exception e) {
            log.error("Neuverknüpfung fehlgeschlagen: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Neuverknüpfung fehlgeschlagen"));
        }
    }

    /**
     * Admin-Backfill für einen Lieferanten, siehe {@link #relinkAlleDokumente()}.
     *
     * @param lieferantId ID des Lieferanten
     * @return Anzahl neu entstandener Verknüpfungen
     */
    @PostMapping("/lieferant/{lieferantId}/relink")
    public ResponseEntity<Map<String, Object>> relinkByLieferant(@PathVariable Long lieferantId) {
        log.info("Starte Neuverknüpfung für Lieferant {}...", lieferantId);
        
        try {
            int verknuepft = verknuepfung.relinkDokumenteByLieferant(lieferantId);
            
            return ResponseEntity.ok(Map.of(
                    "lieferantId", lieferantId,
                    "message", "Fehlende Verknüpfungen ergänzt",
                    "neuVerknuepft", verknuepft));
        } catch (Exception e) {
            log.error("Neuverknüpfung fehlgeschlagen für Lieferant {}: {}", lieferantId, e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Neuverknüpfung fehlgeschlagen"));
        }
    }

    // ==================== EMAIL ATTACHMENT PROCESSING ====================

    /**
     * Verarbeitet alle Anhänge von Lieferanten-zugeordneten E-Mails.
     * Erstellt LieferantDokumente für PDF/XML-Anhänge und analysiert sie mit KI.
     * 
     * Dieser Endpoint ist nützlich, wenn E-Mails bereits Lieferanten zugeordnet
     * wurden,
     * aber die Anhänge noch nicht als LieferantDokumente verarbeitet wurden.
     * 
     * @return Statistik über verarbeitete E-Mails und erstellte Dokumente
     */
    @PostMapping("/process-assigned-emails")
    public ResponseEntity<Map<String, Object>> processAssignedEmailAttachments() {
        log.info("Starte Verarbeitung aller Lieferanten-E-Mail-Anhänge...");

        // Finde alle E-Mails die einem Lieferanten zugeordnet sind
        List<Email> lieferantEmails = emailRepository.findLieferantEmails();

        int emailsVerarbeitet = 0;
        int dokumenteErstellt = 0;
        int emailsUebersprungen = 0;
        int fehler = 0;

        for (Email email : lieferantEmails) {
            try {
                // Prüfe ob E-Mail überhaupt Anhänge hat
                if (email.getAttachments() == null || email.getAttachments().isEmpty()) {
                    emailsUebersprungen++;
                    continue;
                }

                // Verarbeite die Anhänge
                int created = emailAttachmentProcessingService.processLieferantAttachments(email);
                if (created > 0) {
                    dokumenteErstellt += created;
                    emailsVerarbeitet++;
                    log.info("E-Mail {} verarbeitet: {} Dokumente erstellt (Lieferant: {})",
                            email.getId(), created,
                            email.getLieferant() != null ? email.getLieferant().getLieferantenname() : "?");
                } else {
                    emailsUebersprungen++;
                }
            } catch (Exception e) {
                fehler++;
                log.error("Fehler bei Verarbeitung von E-Mail {}: {}", email.getId(), e.getMessage());
            }
        }

        log.info(
                "E-Mail-Anhang-Verarbeitung abgeschlossen: {} E-Mails verarbeitet, {} Dokumente erstellt, {} übersprungen, {} Fehler",
                emailsVerarbeitet, dokumenteErstellt, emailsUebersprungen, fehler);

        return ResponseEntity.ok(Map.of(
                "emailsGesamt", lieferantEmails.size(),
                "emailsVerarbeitet", emailsVerarbeitet,
                "dokumenteErstellt", dokumenteErstellt,
                "emailsUebersprungen", emailsUebersprungen,
                "fehler", fehler));
    }

    /**
     * Verarbeitet alle Anhänge einer bestimmten Lieferanten-E-Mail.
     * Erstellt LieferantDokumente für PDF/XML-Anhänge und analysiert sie mit KI.
     */
    @PostMapping("/process-email/{emailId}")
    public ResponseEntity<Map<String, Object>> processEmailAttachments(@PathVariable Long emailId) {
        log.info("Starte Verarbeitung von E-Mail-Anhängen für E-Mail {}", emailId);

        Email email = emailRepository.findById(emailId).orElse(null);
        if (email == null) {
            return ResponseEntity.notFound().build();
        }

        if (email.getLieferant() == null) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "E-Mail ist keinem Lieferanten zugeordnet",
                    "emailId", emailId));
        }

        try {
            int dokumenteErstellt = emailAttachmentProcessingService.processLieferantAttachments(email);

            return ResponseEntity.ok(Map.of(
                    "emailId", emailId,
                    "lieferantId", email.getLieferant().getId(),
                    "lieferantName", email.getLieferant().getLieferantenname(),
                    "dokumenteErstellt", dokumenteErstellt));
        } catch (Exception e) {
            log.error("Fehler bei Verarbeitung von E-Mail {}: {}", emailId, e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", e.getMessage(),
                    "emailId", emailId));
        }
    }

    /**
     * Verarbeitet alle E-Mail-Anhänge eines bestimmten Lieferanten.
     * Erstellt LieferantDokumente für PDF/XML-Anhänge und analysiert sie mit KI.
     * 
     * @param lieferantId ID des Lieferanten
     * @return Statistik über verarbeitete E-Mails und erstellte Dokumente
     */
    @PostMapping("/lieferant/{lieferantId}/process-emails")
    public ResponseEntity<Map<String, Object>> processLieferantEmailAttachments(@PathVariable Long lieferantId) {
        log.info("Starte Verarbeitung aller E-Mail-Anhänge für Lieferant {}", lieferantId);

        // Finde alle E-Mails die diesem Lieferanten zugeordnet sind
        List<Email> lieferantEmails = emailRepository.findByLieferantIdOrderBySentAtDesc(lieferantId);

        if (lieferantEmails.isEmpty()) {
            return ResponseEntity.ok(Map.of(
                    "lieferantId", lieferantId,
                    "message", "Keine E-Mails für diesen Lieferanten gefunden",
                    "emailsGesamt", 0,
                    "dokumenteErstellt", 0));
        }

        String lieferantName = lieferantEmails.getFirst().getLieferant() != null
                ? lieferantEmails.getFirst().getLieferant().getLieferantenname()
                : "Unbekannt";

        int emailsVerarbeitet = 0;
        int dokumenteErstellt = 0;
        int emailsUebersprungen = 0;
        int fehler = 0;

        for (Email email : lieferantEmails) {
            try {
                // Prüfe ob E-Mail überhaupt Anhänge hat
                if (email.getAttachments() == null || email.getAttachments().isEmpty()) {
                    emailsUebersprungen++;
                    continue;
                }

                // Verarbeite die Anhänge
                int created = emailAttachmentProcessingService.processLieferantAttachments(email);
                if (created > 0) {
                    dokumenteErstellt += created;
                    emailsVerarbeitet++;
                    log.info("E-Mail {} verarbeitet: {} Dokumente erstellt", email.getId(), created);
                } else {
                    emailsUebersprungen++;
                }
            } catch (Exception e) {
                fehler++;
                log.error("Fehler bei Verarbeitung von E-Mail {}: {}", email.getId(), e.getMessage());
            }
        }

        log.info("E-Mail-Verarbeitung für Lieferant {} abgeschlossen: {} E-Mails verarbeitet, {} Dokumente erstellt",
                lieferantId, emailsVerarbeitet, dokumenteErstellt);

        return ResponseEntity.ok(Map.of(
                "lieferantId", lieferantId,
                "lieferantName", lieferantName,
                "emailsGesamt", lieferantEmails.size(),
                "emailsVerarbeitet", emailsVerarbeitet,
                "dokumenteErstellt", dokumenteErstellt,
                "emailsUebersprungen", emailsUebersprungen,
                "fehler", fehler));
    }

    // ==================== ADMIN: EINZELDOKUMENT LÖSCHEN ====================

    @DeleteMapping("/{id}")
    public ResponseEntity<?> loescheDokument(@PathVariable Long id, Authentication auth) {
        String adminUsername = auth != null ? auth.getName() : "unbekannt";
        try {
            dokumentService.loescheDokument(id, adminUsername);
            return ResponseEntity.noContent().build();
        } catch (EntityNotFoundException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.unprocessableEntity().body(Map.of("message", e.getMessage()));
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.unprocessableEntity().body(Map.of("message",
                "Dokument ist mit anderen Daten (z.B. Reklamationen) verknüpft und kann nicht gelöscht werden."));
        }
    }

    // ==================== DOWNLOAD ENDPOINT ====================

    /**
     * Download eines LieferantDokuments über seine ID.
     * Fallback-Endpoint für die Bestellungsübersicht.
     */
    @GetMapping("/{dokumentId}/download")
    public ResponseEntity<byte[]> downloadDokument(@PathVariable Long dokumentId,
            @RequestParam(value = "token", required = false) String token,
            Authentication authentication) {
        var sichtbareTypen = zugriffService.sichtbareTypen(token, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        LieferantDokument dokument = dokumentRepository.findById(dokumentId).orElse(null);
        if (dokument == null || !sichtbareTypen.get().contains(dokument.getTyp())) {
            return ResponseEntity.notFound().build();
        }

        Path filePath = dokumentDateiService.findeDatei(dokument).orElse(null);
        if (filePath == null) {
            log.warn("Datei nicht gefunden für Dokument {}", dokumentId);
            return ResponseEntity.notFound().build();
        }

        try {
            byte[] bytes = Files.readAllBytes(filePath);
            String filename = dokument.getEffektiverDateiname() != null
                    ? dokument.getEffektiverDateiname() : ("dokument-" + dokumentId);

            // Eine .svg oder .html wuerde inline und same-origin ausgeliefert
            // gespeichertes XSS ermoeglichen - deshalb Whitelist erlaubter MIME-Types
            // fuer die Inline-Auslieferung (analog BelegController#downloadDatei, der
            // den Typ ebenfalls aus den eigenen Daten nimmt). SVG ist bewusst nicht
            // dabei. Alles ausserhalb der Whitelist geht als attachment +
            // octet-stream + nosniff raus.
            String mime = LieferantDateiAntwort.ermittleMimeTyp(dokument, filename);
            boolean inlineSicher = mime != null && (
                    mime.equals("image/jpeg") || mime.equals("image/jpg")
                 || mime.equals("image/png")  || mime.equals("image/webp")
                 || mime.equals("image/heic") || mime.equals("image/heif")
                 || mime.equals("application/pdf"));

            String contentType = inlineSicher ? mime : "application/octet-stream";
            // ContentDisposition.builder kodiert den Dateinamen RFC-5987-konform (filename*=UTF-8''...)
            // und schuetzt so vor Header-Injection ueber CR/LF oder Anfuehrungszeichen im Dateinamen.
            ContentDisposition disposition = (inlineSicher
                    ? ContentDisposition.inline()
                    : ContentDisposition.attachment())
                    .filename(filename, StandardCharsets.UTF_8).build();

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                    .header(HttpHeaders.CONTENT_TYPE, contentType)
                    .header("X-Content-Type-Options", "nosniff").body(bytes);
        } catch (IOException e) {
            log.error("Fehler beim Lesen der Datei für Dokument {}: {}", dokumentId, e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}
