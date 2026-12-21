package org.example.kalkulationsprogramm.controller;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.dto.offeneposten.BezahltAnfrage;
import org.example.kalkulationsprogramm.dto.offeneposten.EingangsrechnungDto;
import org.example.kalkulationsprogramm.dto.offeneposten.GezahltAnfrage;
import org.example.kalkulationsprogramm.service.offeneposten.EingangsrechnungAnzeige;
import org.example.kalkulationsprogramm.service.offeneposten.EingangsrechnungBezahlung;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.DokumentAnalyseService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.example.kalkulationsprogramm.util.Rechnungsnummern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controller für Offene Posten - Eingangsrechnungen von Lieferanten.
 *
 * Berechtigungslogik (konfigurierbar per Abteilungs-Flag in der DB):
 * - darfRechnungenGenehmigen=true: Sieht ALLE Eingangsrechnungen, kann genehmigen
 * - darfRechnungenSehen=true: Sieht NUR genehmigte Rechnungen
 * - Beide Flags false / Kein Token: Kein Zugriff (leere Liste bzw. 403)
 */
@Slf4j
@RestController
@RequestMapping("/api/offene-posten")
@Validated
@RequiredArgsConstructor
public class OffenePostenController {

    private static final String UNGUELTIGE_ID = "Ungültige ID.";

    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    private final RechnungsGenehmigungRecht recht;
    private final EingangsrechnungAnzeige anzeige;
    private final EingangsrechnungBezahlung bezahlung;
    private final DokumentAnalyseService dokumentAnalyseService;
    private final ProjektRepository projektRepository;
    private final ProjektDokumentRepository projektDokumentRepository;
    private final DateiSpeicherService dateiSpeicherService;
    private final ProjektpreisService projektpreisService;
    private final LieferantDokumentZugriffService zugriffService;

    @Value("${file.upload-dir}")
    private String uploadDir;

    /**
     * Gibt alle offenen (unbezahlten) Eingangsrechnungen zurück.
     *
     * Berechtigungslogik (konfigurierbar pro Abteilung in der DB):
     * - darfRechnungenGenehmigen=true: Alle offenen Rechnungen, kann genehmigen
     * - darfRechnungenSehen=true: NUR genehmigte Rechnungen
     * - Beides false / Kein Token: Leere Liste
     */

    @GetMapping("/eingang")
    public ResponseEntity<List<EingangsrechnungDto>> getOffeneEingangsrechnungen(
            @RequestHeader(value = "X-Auth-Token", required = false) String token,
            Authentication authentication) {

        Set<LieferantDokumentTyp> sichtbareTypen = sichtbareTypen(token, authentication);
        Mitarbeiter mitarbeiter = recht.mitarbeiter(token, authentication);
        boolean darfGenehmigen = RechnungsGenehmigungRecht.darfGenehmigen(mitarbeiter);
        boolean darfSehen = RechnungsGenehmigungRecht.darfSehen(mitarbeiter);

        List<LieferantGeschaeftsdokument> rechnungen;

        if (darfGenehmigen) {
            rechnungen = geschaeftsdokumentRepository.findAllOffeneEingangsrechnungen();
        } else if (darfSehen) {
            rechnungen = geschaeftsdokumentRepository.findAllOffeneGenehmigte();
        } else {
            rechnungen = List.of();
        }

        List<LieferantGeschaeftsdokument> sichtbar = rechnungen.stream()
                .filter(gd -> istSichtbar(gd, sichtbareTypen))
                .toList();
        return ResponseEntity.ok(anzeige.liste(sichtbar, darfGenehmigen));
    }

    /**
     * Gibt alle Eingangsrechnungen zurück (auch bezahlte).
     *
     * Berechtigungslogik (konfigurierbar pro Abteilung in der DB):
     * - darfRechnungenGenehmigen=true: Alle Rechnungen
     * - darfRechnungenSehen=true: NUR genehmigte Rechnungen
     * - Beides false / Kein Token: Leere Liste
     */
    @GetMapping("/eingang/alle")
    public ResponseEntity<List<EingangsrechnungDto>> getAlleEingangsrechnungen(
            @RequestHeader(value = "X-Auth-Token", required = false) String token,
            Authentication authentication) {

        Set<LieferantDokumentTyp> sichtbareTypen = sichtbareTypen(token, authentication);
        Mitarbeiter mitarbeiter = recht.mitarbeiter(token, authentication);
        boolean darfGenehmigen = RechnungsGenehmigungRecht.darfGenehmigen(mitarbeiter);
        boolean darfSehen = RechnungsGenehmigungRecht.darfSehen(mitarbeiter);

        List<LieferantGeschaeftsdokument> rechnungen;

        if (darfGenehmigen) {
            rechnungen = geschaeftsdokumentRepository.findAllEingangsrechnungen();
        } else if (darfSehen) {
            rechnungen = geschaeftsdokumentRepository.findAllGenehmigte();
        } else {
            rechnungen = List.of();
        }

        List<LieferantGeschaeftsdokument> sichtbar = rechnungen.stream()
                .filter(gd -> istSichtbar(gd, sichtbareTypen))
                .toList();
        return ResponseEntity.ok(anzeige.liste(sichtbar, darfGenehmigen));
    }

    /**
     * Haken „Bezahlt“ setzen (optional mit dem tatsächlich gezahlten Bruttobetrag, sonst der
     * Vorschlag) oder herausnehmen – Regeln in {@link EingangsrechnungBezahlung}.
     */
    @PutMapping("/eingang/{id}/bezahlt")
    public EingangsrechnungDto setBezahltStatus(
            @PathVariable @Positive(message = UNGUELTIGE_ID) Long id,
            @RequestBody(required = false) BezahltAnfrage body,
            @RequestHeader(value = "X-Auth-Token", required = false) String token,
            Authentication authentication) {
        return bezahlung.setzeBezahlt(id, body, token, authentication);
    }

    /** Gezahlten Betrag einer schon bezahlten Rechnung ändern. */
    @PatchMapping("/eingang/{id}/gezahlt")
    public EingangsrechnungDto aendereGezahlt(
            @PathVariable @Positive(message = UNGUELTIGE_ID) Long id,
            @RequestBody(required = false) GezahltAnfrage body,
            @RequestHeader(value = "X-Auth-Token", required = false) String token,
            Authentication authentication) {
        return bezahlung.aendereGezahlt(id, body == null ? null : body.gezahltBrutto(), token, authentication);
    }

    /**
     * Setzt den genehmigt-Status einer Eingangsrechnung.
     * Nur Mitarbeiter mit darfRechnungenGenehmigen dürfen genehmigen.
     */
    @PatchMapping("/eingang/{id}/genehmigen")
    @Transactional
    public ResponseEntity<EingangsrechnungDto> setGenehmigtStatus(
            @PathVariable Long id,
            @RequestBody Map<String, Boolean> body,
            @RequestHeader(value = "X-Auth-Token", required = false) String token,
            Authentication authentication) {

        recht.pruefeGenehmigen(token, authentication);

        Set<LieferantDokumentTyp> sichtbareTypen = sichtbareTypen(token, authentication);
        LieferantGeschaeftsdokument gd = geschaeftsdokumentRepository.findById(id).orElse(null);
        if (gd == null || !istSichtbar(gd, sichtbareTypen)) {
            return ResponseEntity.notFound().build();
        }

        Boolean genehmigt = body.getOrDefault("genehmigt", false);
        gd.setGenehmigt(genehmigt);

        LieferantGeschaeftsdokument saved = geschaeftsdokumentRepository.save(gd);
        return ResponseEntity.ok(anzeige.eine(saved, true));
    }

    // ==================== Ausgangsrechnungen manuell ====================

    /**
     * Analysiert eine hochgeladene Datei per Gemini AI und gibt die extrahierten
     * Rechnungsdaten zurück (Vorschau, ohne Speicherung).
     */
    @PostMapping("/ausgang/analyze")
    public ResponseEntity<?> analyzeAusgangsrechnung(
            @RequestParam("datei") MultipartFile datei) {
        if (datei.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Keine Datei hochgeladen"));
        }
        try {
            // Temporäre Datei erstellen für Analyse
            String originalFilename = StringUtils.cleanPath(
                    datei.getOriginalFilename() != null ? datei.getOriginalFilename() : "upload.pdf");
            if (originalFilename.contains("..") || originalFilename.contains("/") || originalFilename.contains("\\")) {
                return ResponseEntity.badRequest().body(Map.of("error", "Ungültiger Dateiname"));
            }
            Path tempDir = Files.createTempDirectory("ausgang-analyze-");
            Path tempFile = tempDir.resolve(originalFilename);
            datei.transferTo(tempFile.toFile());

            try {
                LieferantDokumentDto.AnalyzeResponse result =
                        dokumentAnalyseService.analyzeFile(tempFile, originalFilename);
                if (result == null) {
                    return ResponseEntity.ok(Map.of("error", "Analyse fehlgeschlagen - bitte manuell ausfüllen"));
                }
                return ResponseEntity.ok(result);
            } finally {
                // Temp-Dateien aufräumen
                Files.deleteIfExists(tempFile);
                Files.deleteIfExists(tempDir);
            }
        } catch (Exception e) {
            log.error("Fehler bei Ausgangsrechnung-Analyse: {}", e.getMessage(), e);
            return ResponseEntity.ok(Map.of("error", "Analyse fehlgeschlagen: " + e.getMessage()));
        }
    }

    /**
     * Importiert eine manuell hochgeladene Ausgangsrechnung als offenen Posten.
     * Erstellt ein ProjektGeschaeftsdokument mit Zuordnung zum Projekt.
     */
    @PostMapping("/ausgang/import")
    @Transactional
    public ResponseEntity<?> importAusgangsrechnung(
            @RequestParam("datei") MultipartFile datei,
            @RequestParam("projektId") Long projektId,
            @RequestParam("rechnungsnummer") String rechnungsnummer,
            @RequestParam(value = "rechnungsdatum", required = false) String rechnungsdatumStr,
            @RequestParam(value = "faelligkeitsdatum", required = false) String faelligkeitsdatumStr,
            @RequestParam(value = "betragBrutto", required = false) String betragBruttoStr,
            @RequestParam(value = "geschaeftsdokumentart", required = false, defaultValue = "Rechnung") String geschaeftsdokumentart) {

        if (datei.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Keine Datei hochgeladen"));
        }
        if (!StringUtils.hasText(rechnungsnummer)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Rechnungsnummer ist erforderlich"));
        }
        // Der Betrag bildet bei Projekten ohne Angebot/AB den Auftragspreis. Ohne ihn
        // liesse sich weder der Preis noch der Bezahlt-Status ableiten.
        if (!StringUtils.hasText(betragBruttoStr)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Rechnungsbetrag ist erforderlich"));
        }
        BigDecimal betragBrutto;
        try {
            betragBrutto = new BigDecimal(betragBruttoStr.trim());
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "Rechnungsbetrag ist keine gültige Zahl"));
        }
        if (betragBrutto.signum() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "Rechnungsbetrag muss größer als 0 sein"));
        }

        Projekt projekt = projektRepository.findById(projektId).orElse(null);
        if (projekt == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Projekt nicht gefunden"));
        }

        // Duplikat-Prüfung, auch mit/ohne Typ-Kürzel: "2025/03/00012" ist dieselbe Rechnung wie
        // "RE-2025/03/00012" (Issue #503 – sonst zählt sie doppelt).
        if (projektDokumentRepository.existsRechnungsnummer(Rechnungsnummern.schreibweisen(rechnungsnummer))) {
            return ResponseEntity.status(409).body(Map.of("error",
                    "Rechnungsnummer '" + rechnungsnummer + "' ist schon erfasst (auch mit oder ohne „RE-“)."));
        }

        try {
            // Datei speichern
            ProjektDokument saved = dateiSpeicherService.speichereDatei(
                    datei, projektId, DokumentGruppe.GESCHAEFTSDOKUMENTE);

            // Falls speichereDatei kein ProjektGeschaeftsdokument erstellt hat (z.B. bei Nicht-ZUGFeRD),
            // müssen wir es zu einem upgraden
            ProjektGeschaeftsdokument geschaeftsdokument;
            if (saved instanceof ProjektGeschaeftsdokument existing) {
                geschaeftsdokument = existing;
            } else {
                // Bestehenden Eintrag löschen und als Geschäftsdokument neu anlegen
                String gespeicherterDateiname = saved.getGespeicherterDateiname();
                String originalDateiname = saved.getOriginalDateiname();
                String dateityp = saved.getDateityp();
                Long dateiGroesse = saved.getDateigroesse();
                projektDokumentRepository.delete(saved);
                projektDokumentRepository.flush();

                geschaeftsdokument = new ProjektGeschaeftsdokument();
                geschaeftsdokument.setProjekt(projekt);
                geschaeftsdokument.setOriginalDateiname(originalDateiname);
                geschaeftsdokument.setGespeicherterDateiname(gespeicherterDateiname);
                geschaeftsdokument.setDateityp(dateityp);
                geschaeftsdokument.setDateigroesse(dateiGroesse);
                geschaeftsdokument.setUploadDatum(LocalDate.now());
                geschaeftsdokument.setDokumentGruppe(DokumentGruppe.GESCHAEFTSDOKUMENTE);
            }

            // Metadaten setzen
            geschaeftsdokument.setDokumentid(rechnungsnummer);
            geschaeftsdokument.setGeschaeftsdokumentart(geschaeftsdokumentart);
            // Extern erstellte und hier nur nacherfasste Ausgangsrechnungen
            // gelten für die Projektübersicht als bereits abgerechnet. Der
            // Arbeitsstatus des Projekts bleibt davon unberührt.
            geschaeftsdokument.setBezahlt(true);

            if (StringUtils.hasText(rechnungsdatumStr)) {
                geschaeftsdokument.setRechnungsdatum(LocalDate.parse(rechnungsdatumStr));
            }
            if (StringUtils.hasText(faelligkeitsdatumStr)) {
                geschaeftsdokument.setFaelligkeitsdatum(LocalDate.parse(faelligkeitsdatumStr));
            }
            geschaeftsdokument.setBruttoBetrag(betragBrutto);

            ProjektGeschaeftsdokument result = projektDokumentRepository.save(geschaeftsdokument);
            // Auftragspreis und Bezahlt-Status neu aus den Dokumenten ableiten – bei
            // Projekten ohne Angebot/AB bildet erst diese Rechnung den Preis.
            projektpreisService.aktualisiereProjektPreisAusDokumenten(projektId);
            log.info("Manuelle Ausgangsrechnung importiert: {} für Projekt {} (ID: {})",
                    rechnungsnummer, projekt.getBauvorhaben(), result.getId());

            return ResponseEntity.ok(Map.of(
                    "id", result.getId(),
                    "rechnungsnummer", rechnungsnummer,
                    "projektId", projektId
            ));
        } catch (Exception e) {
            log.error("Fehler beim Import der Ausgangsrechnung: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of("error", "Import fehlgeschlagen: " + e.getMessage()));
        }
    }

    // ==================== Hilfsmethoden ====================

    /** Sichtbare Dokumenttypen des Aufrufers; wer nicht zuzuordnen ist, sieht keinen Typ. */
    private Set<LieferantDokumentTyp> sichtbareTypen(String token, Authentication authentication) {
        return zugriffService.sichtbareTypen(token, authentication)
                .orElseGet(() -> EnumSet.noneOf(LieferantDokumentTyp.class));
    }

    /** Dokumenttyp muss laut Abteilungsrechten des Aufrufers sichtbar sein. */
    private boolean istSichtbar(LieferantGeschaeftsdokument gd, Set<LieferantDokumentTyp> sichtbareTypen) {
        return gd.getDokument() != null && sichtbareTypen.contains(gd.getDokument().getTyp());
    }
}
