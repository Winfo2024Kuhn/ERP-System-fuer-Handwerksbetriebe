package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDokumentResponseDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterDto;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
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

@RestController
@RequestMapping("/api/mitarbeiter")
@RequiredArgsConstructor
public class MitarbeiterController {

    private final MitarbeiterService service;
    private final MitarbeiterSeiten mitarbeiterSeiten;
    private final LohnZugriff lohnZugriff;

    /** Alle Mitarbeiter auf einmal – für Auswahllisten. Die Seite „Mitarbeiter“ nutzt {@code /seite}. */
    @GetMapping
    public ResponseEntity<List<MitarbeiterDto>> list(Authentication authentication) {
        Zugang zugang = zugang(authentication);
        List<MitarbeiterDto> liste = service.list();
        liste.forEach(zugang::verbergeFremdes);
        return ResponseEntity.ok(liste);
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
        Zugang zugang = zugang(authentication);
        MitarbeiterFilter filter = new MitarbeiterFilter(suche, abteilungId, aktiv);
        Seite<MitarbeiterDto> ergebnis = mitarbeiterSeiten.seite(seite, groesse, filter);
        ergebnis.eintraege().forEach(zugang::verbergeFremdes);
        return ergebnis;
    }

    @GetMapping("/{id}")
    public ResponseEntity<MitarbeiterDto> get(@PathVariable Long id, Authentication authentication) {
        Zugang zugang = zugang(authentication);
        return service.findById(id)
                .map(zugang::verbergeFremdes)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<MitarbeiterDto> create(@RequestBody MitarbeiterErstellenDto dto, Authentication authentication) {
        Zugang zugang = zugang(authentication);
        return ResponseEntity.ok(zugang.verbergeFremdes(service.save(null, dto, zugang.speicherRechte())));
    }

    @PutMapping("/{id}")
    public ResponseEntity<MitarbeiterDto> update(@PathVariable Long id, @RequestBody MitarbeiterErstellenDto dto,
            Authentication authentication) {
        Zugang zugang = zugang(authentication);
        return ResponseEntity.ok(zugang.verbergeFremdes(service.save(id, dto, zugang.speicherRechte())));
    }

    /**
     * Lohnbeträge ({@link MitarbeiterLohnfelder}) sieht und ändert nur, wen {@link LohnZugriff} durchlässt
     * (Admin, Geschäftsführung, Abteilung mit „Löhne sehen“); ohne dieses Recht bleiben sie beim
     * Speichern unverändert. Geschäftsführer-Haken und Abteilungen ändern nur Admins. Den Anmelde-Code
     * enthält das DTO nie (nur {@code hatAnmeldeCode}); anzeigen und erneuern läuft über
     * {@link MitarbeiterAnmeldeCodeController}.
     */
    private record Zugang(boolean admin, boolean mitLohn) {
        MitarbeiterService.Rechte speicherRechte() {
            return new MitarbeiterService.Rechte(admin, mitLohn);
        }

        MitarbeiterDto verbergeFremdes(MitarbeiterDto dto) {
            return mitLohn ? dto : MitarbeiterLohnfelder.verberge(dto);
        }
    }

    private Zugang zugang(Authentication authentication) {
        boolean admin = authentication != null && authentication.getPrincipal() instanceof FrontendUserPrincipal p
                && p.hasRole(FrontendUserRole.ADMIN);
        return new Zugang(admin, lohnZugriff.darfLohnSehen(authentication));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        try {
            service.delete(id);
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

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

    @PostMapping("/{id}/notizen")
    public ResponseEntity<org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterNotizDto> createNotiz(
            @PathVariable Long id, @RequestBody String inhalt) {
        return ResponseEntity.ok(service.createNotiz(id, inhalt));
    }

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

    @DeleteMapping("/stundenlohn-historie/{eintragId}")
    public ResponseEntity<Void> deleteStundenlohn(@PathVariable Long eintragId) {
        service.deleteStundenlohn(eintragId);
        return ResponseEntity.noContent().build();
    }
}
