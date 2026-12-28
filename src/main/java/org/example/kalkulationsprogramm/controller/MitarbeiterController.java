package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.service.MitarbeiterFilter;
import org.example.kalkulationsprogramm.service.MitarbeiterSeiten;
import org.example.kalkulationsprogramm.service.MitarbeiterService;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterLohnfelder;
import org.springframework.security.core.Authentication;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Mitarbeiter-Stammdaten, Dokumente, Notizen und Stundenlohn-Verlauf. Ansehen dürfen sie alle Angemeldeten, ändern am
 * PC nur Admins ({@link NurAdminAmPc}). Lohnbeträge ({@link MitarbeiterLohnfelder}) bekommt nur, wen
 * {@link LohnZugriff} durchlässt (Admin, Geschäftsführung, Abteilung mit „Löhne sehen“). Den Anmelde-Code enthält das
 * DTO nie (nur {@code hatAnmeldeCode}); anzeigen und erneuern läuft über {@link MitarbeiterAnmeldeCodeController}.
 */
@RestController
@RequestMapping("/api/mitarbeiter")
@RequiredArgsConstructor
public class MitarbeiterController {

    private static final String NUR_ADMINS = "Mitarbeiter ändern nur Admins. Bitte melde dich bei einem Admin.";

    private final MitarbeiterService service;
    private final MitarbeiterSeiten mitarbeiterSeiten;
    private final LohnZugriff lohnZugriff;

    /** Alle Mitarbeiter auf einmal – für Auswahllisten. Die Seite „Mitarbeiter“ nutzt {@code /seite}. */
    @GetMapping
    public ResponseEntity<List<MitarbeiterDto>> list(Authentication authentication) {
        return ResponseEntity.ok(ohneFremdenLohn(service.list(), authentication));
    }

    /**
     * Mitarbeiter-Übersicht in Seiten ({@link MitarbeiterSeiten}: Grenzen, Suche, Reihenfolge), im gemeinsamen
     * Seiten-Format {@link Seite}. Optional gefiltert nach Abteilung ({@code abteilungId}, ≤ 0 → 400 „Ungültige
     * Abteilung.“) und Aktiv ({@code aktiv=true}/{@code false}, fehlt = alle), kombinierbar mit der Suche.
     * Lohnfelder werden wie bei der Liste verborgen.
     */
    @GetMapping("/seite")
    public Seite<MitarbeiterDto> seite(@RequestParam(name = "seite", defaultValue = "0") int seite,
            @RequestParam(name = "groesse", defaultValue = MitarbeiterSeiten.STANDARD_GROESSE_TEXT) int groesse,
            @RequestParam(name = "suche", required = false) String suche,
            @RequestParam(name = "abteilungId", required = false) Long abteilungId,
            @RequestParam(name = "aktiv", required = false) Boolean aktiv,
            Authentication authentication) {
        MitarbeiterFilter filter = new MitarbeiterFilter(suche, abteilungId, aktiv);
        Seite<MitarbeiterDto> ergebnis = mitarbeiterSeiten.seite(seite, groesse, filter);
        ohneFremdenLohn(ergebnis.eintraege(), authentication);
        return ergebnis;
    }

    @GetMapping("/{id}")
    public ResponseEntity<MitarbeiterDto> get(@PathVariable Long id, Authentication authentication) {
        return service.findById(id)
                .map(dto -> ohneFremdenLohn(List.of(dto), authentication).getFirst())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /** Leert die Lohnbeträge, wenn der Angemeldete keine Löhne sehen darf. */
    private List<MitarbeiterDto> ohneFremdenLohn(List<MitarbeiterDto> mitarbeiter, Authentication authentication) {
        if (!lohnZugriff.darfLohnSehen(authentication)) {
            mitarbeiter.forEach(MitarbeiterLohnfelder::verberge);
        }
        return mitarbeiter;
    }

    @NurAdminAmPc(NUR_ADMINS)
    @PostMapping
    public ResponseEntity<MitarbeiterDto> create(@RequestBody MitarbeiterErstellenDto dto) {
        return ResponseEntity.ok(service.save(null, dto));
    }

    @NurAdminAmPc(NUR_ADMINS)
    @PutMapping("/{id}")
    public ResponseEntity<MitarbeiterDto> update(@PathVariable Long id, @RequestBody MitarbeiterErstellenDto dto) {
        return ResponseEntity.ok(service.save(id, dto));
    }

    @NurAdminAmPc(NUR_ADMINS)
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        try {
            service.delete(id);
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    @NurAdminAmPc(NUR_ADMINS)
    @PostMapping(value = "/{id}/dokumente", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MitarbeiterDokumentResponseDto> uploadDokument(@PathVariable Long id,
            @RequestParam("datei") MultipartFile datei,
            @RequestParam(value = "gruppe", required = false) DokumentGruppe gruppe) {
        return ResponseEntity.ok(service.uploadDokument(id, datei, gruppe));
    }

    @GetMapping("/{id}/dokumente")
    public ResponseEntity<List<MitarbeiterDokumentResponseDto>> listDokumente(@PathVariable Long id) {
        return ResponseEntity.ok(service.listDokumente(id));
    }

    // ==================== NOTIZEN ENDPOINTS ====================

    @GetMapping("/{id}/notizen")
    public ResponseEntity<List<org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterNotizDto>> listNotizen(
            @PathVariable Long id) {
        return ResponseEntity.ok(service.listNotizen(id));
    }

    @NurAdminAmPc(NUR_ADMINS)
    @PostMapping("/{id}/notizen")
    public ResponseEntity<org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterNotizDto> createNotiz(
            @PathVariable Long id, @RequestBody String inhalt) {
        return ResponseEntity.ok(service.createNotiz(id, inhalt));
    }

    @NurAdminAmPc(NUR_ADMINS)
    @DeleteMapping("/notizen/{notizId}")
    public ResponseEntity<Void> deleteNotiz(@PathVariable Long notizId) {
        service.deleteNotiz(notizId);
        return ResponseEntity.noContent().build();
    }

    // ==================== STUNDENLOHN-HISTORIE ENDPOINTS ====================

    @GetMapping("/{id}/stundenlohn-historie")
    public ResponseEntity<List<org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterStundenlohnDto>> listStundenloehne(
            @PathVariable Long id) {
        return ResponseEntity.ok(service.listStundenloehne(id));
    }

    @NurAdminAmPc(NUR_ADMINS)
    @PostMapping("/{id}/stundenlohn-historie")
    public ResponseEntity<?> addStundenlohn(
            @PathVariable Long id,
            @jakarta.validation.Valid @RequestBody org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterStundenlohnDto dto) {
        try {
            return ResponseEntity.ok(service.addStundenlohn(id, dto));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", ex.getMessage()));
        }
    }

    @NurAdminAmPc(NUR_ADMINS)
    @PutMapping("/stundenlohn-historie/{eintragId}")
    public ResponseEntity<?> updateStundenlohn(
            @PathVariable Long eintragId,
            @jakarta.validation.Valid @RequestBody org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterStundenlohnDto dto) {
        try {
            return ResponseEntity.ok(service.updateStundenlohn(eintragId, dto));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", ex.getMessage()));
        }
    }

    @NurAdminAmPc(NUR_ADMINS)
    @DeleteMapping("/stundenlohn-historie/{eintragId}")
    public ResponseEntity<Void> deleteStundenlohn(@PathVariable Long eintragId) {
        service.deleteStundenlohn(eintragId);
        return ResponseEntity.noContent().build();
    }
}
