package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageErstellenDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageListenFilter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageSeiteResponseDto;
import org.example.kalkulationsprogramm.dto.Freigabe.FreigabeStatusKurzDto;
import org.example.kalkulationsprogramm.dto.Produktkategroie.KategorieVorschlagDto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektErstellenDto;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.AnfrageLoeschService;
import org.example.kalkulationsprogramm.service.AnfrageService;
import org.example.kalkulationsprogramm.service.AnfrageSuche;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DokumentFreigabeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Objects;

/**
 * Anfragen anlegen, ändern, suchen und löschen. Notizen: {@link AnfrageNotizController}, Dokumente und
 * E-Rechnung: {@link AnfrageDokumentController} (gleicher Grundpfad).
 */
@RestController
@RequestMapping("/api/anfragen")
@RequiredArgsConstructor
public class AnfrageController {
    private final AnfrageService anfrageService;
    private final AusgangsGeschaeftsDokumentService ausgangsGeschaeftsDokumentService;
    private final KundeRepository kundeRepository;
    private final DokumentFreigabeService dokumentFreigabeService;
    private final AnfrageLoeschService anfrageLoeschService;
    private final AnfrageSuche anfrageSuche;

    /**
     * Liefert pro angefragter Anfrage-ID die jüngste relevante digitale Freigabe
     * (Angebot oder Auftragsbestätigung). Wird vom AnfrageEditor genutzt, um Status-
     * Badges direkt an die Suche-Cards zu hängen.
     */
    @GetMapping("/freigabe-status")
    public ResponseEntity<java.util.Map<Long, FreigabeStatusKurzDto>> freigabeStatus(@RequestParam("ids") List<Long> ids) {
        var byAnfrageId = dokumentFreigabeService.findJuengsteProAnfrage(ids);
        java.util.Map<Long, FreigabeStatusKurzDto> result = new java.util.HashMap<>();
        byAnfrageId.forEach((anfrageId, freigabe) -> result.put(anfrageId, FreigabeStatusKurzDto.builder()
                .status(freigabe.getStatus().name())
                .dokumentArt(freigabe.getDokumentArt())
                .dokumentNummer(freigabe.getDokumentNummer())
                .akzeptiertAm(freigabe.getAkzeptiertAm())
                .ablaufDatum(freigabe.getAblaufDatum())
                .erstelltAm(freigabe.getErstelltAm())
                .build()));
        return ResponseEntity.ok(result);
    }

    @PostMapping
    public ResponseEntity<AnfrageResponseDto> erstelle(@RequestBody AnfrageErstellenDto dto) {
        AnfrageResponseDto created = anfrageService.erstelleAnfrage(dto);
        return ResponseEntity.ok()
                .header("X-Message", "Anfrage gespeichert")
                .body(created);
    }

    @PostMapping(consumes = { MediaType.MULTIPART_FORM_DATA_VALUE })
    public ResponseEntity<AnfrageResponseDto> erstelleMitBild(
            @RequestPart("anfrageDto") AnfrageErstellenDto dto,
            @RequestPart(value = "imageFile", required = false) MultipartFile imageFile) {
        AnfrageResponseDto created = anfrageService.erstelleAnfrage(dto, imageFile);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("X-Message", "Anfrage gespeichert")
                .body(created);
    }

    /**
     * Backward-Compat-Variante: Wird aufgerufen, wenn kein {@code page}-Query-Param
     * gesetzt ist (z.B. EmailCenter-Suche, TerminKalender, ProjektErstellenModal).
     * Liefert weiterhin die ungeseiteten DTOs als flache Liste.
     */
    @GetMapping
    public List<?> liste(@RequestParam(required = false) Integer jahr,
            @RequestParam(required = false) String kundenname,
            @RequestParam(required = false) String kunde,
            @RequestParam(required = false) String bauvorhaben,
            @RequestParam(required = false) String anfragesnummer,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean nurOhneProjekt,
            @RequestParam(required = false) Integer size) {
        // "kunde" als Alias für "kundenname" akzeptieren
        String effektiverKundenname = kundenname != null ? kundenname : kunde;
        List<AnfrageResponseDto> treffer = anfrageSuche.suche(jahr, effektiverKundenname, bauvorhaben,
                anfragesnummer, q, nurOhneProjekt);
        if (MobilePrincipal.current() != null) {
            // Die App zeigt nur offene Anfragen seitenweise – und nur die Felder, die sie anzeigt.
            int grenze = size == null || size < 1 ? MOBIL_STANDARD_ANZAHL : Math.min(size, MOBIL_HOECHSTE_ANZAHL);
            return treffer.stream().filter(a -> !a.isAbgeschlossen()).limit(grenze)
                    .map(org.example.kalkulationsprogramm.dto.Anfrage.AnfrageMobilDto::von).toList();
        }
        return treffer;
    }

    private static final int MOBIL_STANDARD_ANZAHL = 20;
    private static final int MOBIL_HOECHSTE_ANZAHL = 50;

    /**
     * Paginierte Variante: Wird aufgerufen, sobald der Aufrufer einen {@code page}-Param
     * setzt (AnfrageEditor-Liste). Reduziert das DTO-Mapping von N auf {@code size}
     * Anfragen pro Aufruf und entlastet damit den N+1-Pfad in {@code AnfrageDtoMapper}.
     * <p>
     * {@code freigabe} filtert über den Angebots-Status (all/accepted/pending/expired),
     * {@code status} über offen/beendet, {@code herkunft} über webseite/manuell.
     * {@code sortierung} = neu (Standard) oder alt sortiert nach Anlegezeitpunkt.
     * Alle Filter greifen bereits vor der Paginierung – dadurch stehen alle Treffer
     * auf den vorderen Seiten.
     */
    @GetMapping(params = "page")
    public AnfrageSeiteResponseDto listeSeite(@RequestParam(required = false) Integer jahr,
            @RequestParam(required = false) String kundenname,
            @RequestParam(required = false) String kunde,
            @RequestParam(required = false) String bauvorhaben,
            @RequestParam(required = false) String anfragesnummer,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean nurOhneProjekt,
            @RequestParam(required = false) String freigabe,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String herkunft,
            @RequestParam(required = false) String sortierung,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "12") int size) {
        if (MobilePrincipal.current() != null) {
            // Die App blättert nicht; die volle Seitenansicht (Beträge, E-Mails) bleibt im Büro.
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        String effektiverKundenname = kundenname != null ? kundenname : kunde;
        return anfrageSuche.sucheSeiteGefiltert(
                jahr, effektiverKundenname, bauvorhaben, anfragesnummer, q, nurOhneProjekt,
                new AnfrageListenFilter(freigabe, status, herkunft, sortierung), page, size);
    }

    @GetMapping("/jahre")
    public List<Integer> verfuegbareJahre() {
        return anfrageSuche.verfuegbareAnlegeJahre();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<java.util.Map<String, Object>> loesche(@PathVariable Long id,
            @RequestParam(value = "cascadeKunde", defaultValue = "false") boolean cascadeKunde) {
        AnfrageLoeschService.LoeschResult result = anfrageLoeschService.loescheMitPruefung(id, cascadeKunde);
        java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("grund", result.grund().name());
        body.put("hinweis", result.hinweis());
        body.put("kundeMitgeloescht", result.kundeMitgeloescht());
        switch (result.grund()) {
            case OK -> {
                return ResponseEntity.ok(body);
            }
            case NICHT_GEFUNDEN -> {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
            }
            default -> {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
            }
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<AnfrageResponseDto> aktualisiere(@PathVariable Long id,
            @RequestBody AnfrageErstellenDto dto) {
        AnfrageResponseDto aktualisiert = anfrageService.aktualisiereAnfrage(id, dto);
        if (aktualisiert == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .header("X-Message", "Anfrage gespeichert")
                .body(aktualisiert);
    }

    @PatchMapping(value = "/{id}/kurzbeschreibung", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<AnfrageResponseDto> updateKurzbeschreibung(@PathVariable Long id,
            @RequestBody String kurzbeschreibung) {
        AnfrageResponseDto updated = anfrageService.updateAnfrageKurzbeschreibung(id, kurzbeschreibung);
        return updated != null ? ResponseEntity.ok(updated) : ResponseEntity.notFound().build();
    }

    /**
     * Haken "Beendet" setzen oder entfernen. Eigener Weg, damit der Haken in der
     * Liste keine anderen Felder (z. B. die Beschreibung) mitschicken muss.
     */
    @PatchMapping("/{id}/abgeschlossen")
    public ResponseEntity<AnfrageResponseDto> setzeAbgeschlossen(@PathVariable Long id,
            @RequestParam boolean abgeschlossen) {
        AnfrageResponseDto aktualisiert = anfrageService.setzeAbgeschlossen(id, abgeschlossen);
        return aktualisiert != null ? ResponseEntity.ok(aktualisiert) : ResponseEntity.notFound().build();
    }

    @PutMapping(value = "/{id}", consumes = { MediaType.MULTIPART_FORM_DATA_VALUE })
    public ResponseEntity<AnfrageResponseDto> aktualisiereMitBild(@PathVariable Long id,
            @RequestPart("anfrageDto") AnfrageErstellenDto dto,
            @RequestPart(value = "imageFile", required = false) MultipartFile imageFile) {
        AnfrageResponseDto aktualisiert = anfrageService.aktualisiereAnfrage(id, dto, imageFile);
        if (aktualisiert == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .header("X-Message", "Anfrage gespeichert")
                .body(aktualisiert);
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> hole(@PathVariable Long id) {
        AnfrageResponseDto dto = anfrageService.findeDto(id);
        if (dto == null) {
            return ResponseEntity.notFound().build();
        }
        return MobilePrincipal.current() != null
                ? ResponseEntity.ok(org.example.kalkulationsprogramm.dto.Anfrage.AnfrageMobilDto.von(dto))
                : ResponseEntity.ok(dto);
    }

    @GetMapping("/{id}/projekt-vorlage")
    public ResponseEntity<ProjektErstellenDto> projektVorlage(@PathVariable Long id) {
        Anfrage anfrage = anfrageService.finde(id);
        if (anfrage == null) {
            return ResponseEntity.notFound().build();
        }
        ProjektErstellenDto dto = new ProjektErstellenDto();
        dto.setBauvorhaben(anfrage.getBauvorhaben());
        dto.setKunde(anfrage.getKunde().getName());
        dto.setBruttoPreis(anfrage.getBetrag());
        dto.setKundennummer(anfrage.getKunde().getKundennummer());
        dto.setAnlegedatum(anfrage.getAnlegedatum());
        List<String> emails = anfrage.getKundenEmails() == null ? List.of()
                : anfrage.getKundenEmails().stream()
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
        dto.setKundenEmails(emails);
        if (anfrage.getKunde().getKundennummer() != null) {
            dto.setKundenId(kundeRepository.findByKundennummerIgnoreCase(anfrage.getKunde().getKundennummer())
                    .map(Kunde::getId)
                    .orElse(null));
        }
        dto.setAnfrageIds(java.util.List.of(anfrage.getId()));
        return ResponseEntity.ok(dto);
    }

    /**
     * Liefert die aus dem Angebot bzw. der Auftragsbestätigung abgeleiteten
     * Produktkategorien (inkl. aggregierter Mengen) als Vorschlag für die
     * Projektanlage. Wenn eine AB existiert, hat sie Vorrang vor dem Angebot.
     */
    @GetMapping("/{id}/produktkategorien-vorschlag")
    public ResponseEntity<List<KategorieVorschlagDto>> produktkategorienVorschlag(@PathVariable Long id) {
        return ResponseEntity.ok(ausgangsGeschaeftsDokumentService.berechneKategorieVorschlagFuerAnfrage(id));
    }

    /**
     * Fügt eine einzelne E-Mail-Adresse zu den Anfrage-E-Mails hinzu.
     */
    @PostMapping("/{anfrageId}/emails")
    public ResponseEntity<java.util.Map<String, Object>> addAnfrageEmail(
            @PathVariable Long anfrageId,
            @RequestBody java.util.Map<String, String> body) {
        String email = body.get("email");
        if (email == null || email.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", "E-Mail-Adresse fehlt"));
        }
        email = email.trim().toLowerCase();
        Anfrage anfrage = anfrageService.finde(anfrageId);
        if (anfrage == null) {
            return ResponseEntity.notFound().build();
        }
        if (anfrage.getKundenEmails() == null) {
            anfrage.setKundenEmails(new java.util.ArrayList<>());
        }
        if (anfrage.getKundenEmails().contains(email)) {
            return ResponseEntity.ok(java.util.Map.of("message", "E-Mail-Adresse bereits vorhanden", "added", false));
        }
        anfrage.getKundenEmails().add(email);
        anfrageService.speichere(anfrage);
        return ResponseEntity.ok(java.util.Map.of("message", "E-Mail-Adresse gespeichert", "added", true));
    }
}
