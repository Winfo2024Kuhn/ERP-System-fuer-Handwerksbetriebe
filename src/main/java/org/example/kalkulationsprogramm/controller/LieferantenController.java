package org.example.kalkulationsprogramm.controller;

import java.util.Locale;
import java.util.Map;

import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.LieferantRolle;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantArtikelpreisCreateRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantArtikelpreisDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantArtikelpreisPageDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantArtikelpreisUpdateRequest;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantCreateRequestDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantDetailDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantListItemDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantSearchResponseDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantStatistikDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantUpdateRequestDto;
import org.example.kalkulationsprogramm.mapper.LieferantMapper;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.LieferantenSuche;
import org.example.kalkulationsprogramm.service.LieferantArtikelpreisService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.LieferantStammdatenService;
import org.example.kalkulationsprogramm.service.LieferantenDetailService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Lieferanten: Suche, Stammdaten, Details, Kennzahlen, Artikelpreise und E-Mail-Adresse ergänzen.
 *
 * <p>Weitere Bereiche unter {@code /api/lieferanten} haben eigene Controller:
 * Dokumente abrufen/verknüpfen ({@link LieferantDokumentAbrufController}), Dokument-Import
 * ({@link LieferantDokumentImportController}), Notizen ({@link LieferantNotizController}),
 * Bilder ({@link LieferantBildController}), Mail senden ({@link LieferantEmailVersandController}),
 * Ansprechpartner ({@link LieferantAnsprechpartnerController}) und E-Rechnung
 * ({@link LieferantERechnungController}).</p>
 */
@RestController
@RequestMapping("/api/lieferanten")
@RequiredArgsConstructor
public class LieferantenController {

    private final LieferantenRepository lieferantenRepository;
    private final LieferantMapper lieferantMapper;
    private final LieferantenDetailService lieferantenDetailService;
    private final LieferantStammdatenService stammdatenService;
    private final LieferantArtikelpreisService artikelpreisService;
    private final LieferantDokumentZugriffService dokumentZugriffService;

    private static final int MAX_PAGE_SIZE = 1000;
    private static final Map<String, String> ARTIKELPREIS_SORT_FIELDS = Map.of(
            "produktname", "artikel.produktname",
            "werkstoff", "artikel.werkstoff.name",
            "externeArtikelnummer", "externeArtikelnummer",
            "preis", "preis",
            "preisDatum", "preisAenderungsdatum");

    @GetMapping
    public LieferantSearchResponseDto sucheLieferanten(@RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "typ", required = false) String typ,
            @RequestParam(value = "rolle", required = false) String rolle,
            @RequestParam(value = "ort", required = false) String ort,
            @RequestParam(value = "email", required = false) String email,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        int pageIndex = Math.max(page, 0);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Page<Lieferanten> result = lieferantenRepository.findAll(
                LieferantenSuche.spezifikation(query, name, typ, ort, email, rolleAusParameter(rolle)),
                PageRequest.of(pageIndex, pageSize, LieferantenSuche.SORTIERUNG));

        LieferantSearchResponseDto response = new LieferantSearchResponseDto();
        response.setLieferanten(lieferantMapper.toListItems(result.getContent()));
        response.setGesamt(result.getTotalElements());
        response.setSeite(pageIndex);
        response.setSeitenGroesse(pageSize);
        return response;
    }

    private static LieferantRolle rolleAusParameter(String rolle) {
        if (!StringUtils.hasText(rolle)) {
            return null;
        }
        try {
            return LieferantRolle.valueOf(rolle.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Diese Rolle gibt es nicht.");
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public LieferantListItemDto createLieferant(@Valid @RequestBody LieferantCreateRequestDto request) {
        return lieferantMapper.toListItem(stammdatenService.anlegen(request));
    }

    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<LieferantDetailDto> updateLieferant(@PathVariable Long id,
            @Valid @RequestBody LieferantUpdateRequestDto request,
            Authentication authentication) {
        Lieferanten lieferant = lieferantenRepository.findById(id).orElse(null);
        if (lieferant == null) {
            return ResponseEntity.notFound().build();
        }

        stammdatenService.aktualisiere(lieferant, request);

        LieferantDetailDto detail = lieferantenDetailService.loadDetails(id);
        dokumentZugriffService.beschraenkeDokumente(detail, null, authentication);
        return ResponseEntity.ok(detail);
    }

    /**
     * @param nurStammdaten true = ohne Listen, nur Stammdaten und Zähler. So öffnet die
     *                      Detailseite sofort; den Rest holt sie über die Unter-Endpunkte nach.
     */
    @GetMapping("/{id}")
    public ResponseEntity<LieferantDetailDto> getById(@PathVariable Long id,
            @RequestParam(value = "nurStammdaten", defaultValue = "false") boolean nurStammdaten,
            @RequestParam(value = "token", required = false) String token,
            Authentication authentication) {
        // Die App zeigt nur den Namen: Preise, E-Mails und Notizen gehen nicht übers Handy-Gateway raus.
        LieferantDetailDto detail = nurStammdaten || MobilePrincipal.current() != null
                ? lieferantenDetailService.loadStammdaten(id)
                : lieferantenDetailService.loadDetails(id);
        if (detail == null) {
            return ResponseEntity.notFound().build();
        }
        dokumentZugriffService.beschraenkeDokumente(detail, token, authentication);
        return ResponseEntity.ok(detail);
    }

    @GetMapping("/{id}/statistik")
    public ResponseEntity<LieferantStatistikDto> getStatistik(@PathVariable Long id,
            @RequestParam(value = "token", required = false) String token,
            Authentication authentication) {
        // Kennzahlen aus Rechnungen/Auftragsbestätigungen nur für Aufrufer, die diese Typen sehen dürfen.
        var sichtbareTypen = dokumentZugriffService.sichtbareTypen(token, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        LieferantStatistikDto statistik = lieferantenDetailService.loadStatistik(id);
        if (statistik == null) {
            return ResponseEntity.notFound().build();
        }
        dokumentZugriffService.beschraenkeStatistik(statistik, sichtbareTypen.get());
        return ResponseEntity.ok(statistik);
    }

    @GetMapping("/{id}/artikelpreise")
    public ResponseEntity<LieferantArtikelpreisPageDto> listArtikelpreise(@PathVariable Long id,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "50") int size,
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "sort", defaultValue = "preisDatum") String sort,
            @RequestParam(value = "dir", defaultValue = "desc") String direction) {
        int pageIndex = Math.max(page, 0);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String sortKey = ARTIKELPREIS_SORT_FIELDS.getOrDefault(sort, "preisAenderungsdatum");
        Sort.Direction sortDirection = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Page<LieferantArtikelpreisDto> result = artikelpreisService.suche(id, query,
                PageRequest.of(pageIndex, pageSize, Sort.by(new Sort.Order(sortDirection, sortKey))));
        LieferantArtikelpreisPageDto response = new LieferantArtikelpreisPageDto();
        response.setArtikelpreise(result.getContent());
        response.setGesamt(result.getTotalElements());
        response.setSeite(result.getNumber());
        response.setSeitenGroesse(result.getSize());
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}/artikelpreise/{artikelId}")
    public ResponseEntity<LieferantArtikelpreisDto> updateArtikelpreis(@PathVariable Long id,
            @PathVariable Long artikelId,
            @Valid @RequestBody LieferantArtikelpreisUpdateRequest request) {
        return artikelpreisService.aktualisiere(id, artikelId, request.preis(), request.externeArtikelnummer())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/artikelpreise")
    public ResponseEntity<LieferantArtikelpreisDto> createArtikelpreis(@PathVariable Long id,
            @Valid @RequestBody LieferantArtikelpreisCreateRequest request) {
        return artikelpreisService.anlegen(id, request.artikelId(), request.preis(), request.externeArtikelnummer())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Fügt eine einzelne E-Mail-Adresse zu den Lieferanten-E-Mails hinzu.
     */
    @PostMapping(value = "/{id}/emails", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    public ResponseEntity<Map<String, Object>> addLieferantEmail(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        String email = body.get("email");
        if (!StringUtils.hasText(email)) {
            return ResponseEntity.badRequest().body(Map.of("error", "E-Mail-Adresse fehlt"));
        }

        Lieferanten lieferant = lieferantenRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lieferant nicht gefunden"));

        if (!stammdatenService.fuegeEmailHinzu(lieferant, email)) {
            return ResponseEntity.ok(Map.of("message", "E-Mail-Adresse bereits vorhanden", "added", false));
        }
        return ResponseEntity.ok(Map.of("message", "E-Mail-Adresse gespeichert", "added", true));
    }
}
