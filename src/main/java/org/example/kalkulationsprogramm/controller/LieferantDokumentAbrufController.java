package org.example.kalkulationsprogramm.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.dto.PositionsTrefferDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.example.kalkulationsprogramm.service.LieferantDokumentSucheService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Dokumente eines Lieferanten abrufen (Liste, Positionssuche, Download), zur Belegkette
 * verknüpfen und die Dokumentrechte eines Mitarbeiters abfragen. Alles nur für die
 * Dokumenttypen, die der Aufrufer laut Abteilungsrechten sehen darf
 * ({@link LieferantDokumentZugriffService}); Aufrufer ist das Mitarbeiter-Token (Handy)
 * oder die Session (PC), beides fehlt → 401.
 *
 * <p>Nicht zu verwechseln mit {@link LieferantDokumentController} unter
 * {@code /api/lieferant-dokumente} (einzelne Dokumente über ihre ID).</p>
 */
@RestController
@RequestMapping("/api/lieferanten")
@RequiredArgsConstructor
public class LieferantDokumentAbrufController {

    private final LieferantenRepository lieferantenRepository;
    private final LieferantDokumentRepository lieferantDokumentRepository;
    private final LieferantDokumentService dokumentService;
    private final LieferantDokumentZugriffService dokumentZugriffService;
    private final LieferantDokumentSucheService dokumentSucheService;
    private final LieferantDokumentDateiService dokumentDateiService;
    private final AnmeldeCodes anmeldeCodes;

    /** Dokumente des Lieferanten, beschränkt auf die sichtbaren Typen (optional nur ein {@code typ}). */
    @GetMapping("/{id}/dokumente")
    public ResponseEntity<List<LieferantDokumentDto.Response>> listDokumente(
            @PathVariable Long id,
            @RequestParam(value = "typ", required = false) LieferantDokumentTyp typ,
            @RequestParam(value = "token", required = false) String token,
            Authentication authentication) {
        var sichtbareTypen = dokumentZugriffService.sichtbareTypen(token, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!lieferantenRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        var dokumente = dokumentService.getDokumenteFiltered(id, sichtbareTypen.get(), typ);
        return ResponseEntity.ok(dokumentZugriffService.beschraenkeDokumente(dokumente, sichtbareTypen.get()));
    }

    /**
     * Sucht Dokumente des Lieferanten über ihre Positionen (Material, Werkstoff, Charge,
     * Abmessung, Artikelnummer) – mit denselben Dokumentrechten wie {@link #listDokumente}.
     */
    @GetMapping("/{id}/dokumente/positionssuche")
    public ResponseEntity<List<PositionsTrefferDto>> suchePositionen(
            @PathVariable Long id,
            @RequestParam(value = "q", required = false) String q,
            @RequestParam(value = "token", required = false) String token,
            Authentication authentication) {
        var sichtbareTypen = dokumentZugriffService.sichtbareTypen(token, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!lieferantenRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(new ArrayList<>(
                dokumentSucheService.suchePositionen(q, id, sichtbareTypen.get(), null, null).values()));
    }

    /**
     * Verknüpft ein Dokument mit anderen Dokumenten (Belegkette). Quelle wie Ziele müssen
     * Dokumenttypen sein, die der Aufrufer sehen darf; sonst 404.
     */
    @PostMapping("/{lieferantId}/dokumente/{dokumentId}/verknuepfen")
    public ResponseEntity<LieferantDokumentDto.Response> addVerknuepfungen(
            @PathVariable Long lieferantId,
            @PathVariable Long dokumentId,
            @RequestBody Set<Long> verknuepfteIds,
            @RequestParam(value = "token", required = false) String token,
            Authentication authentication) {
        var sichtbareTypen = dokumentZugriffService.sichtbareTypen(token, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (verknuepfteIds == null || verknuepfteIds.contains(null)) {
            return ResponseEntity.badRequest().build();
        }
        var typen = sichtbareTypen.get();
        var quelle = lieferantDokumentRepository.findById(dokumentId).orElse(null);
        if (quelle == null || !typen.contains(quelle.getTyp()) || quelle.getLieferant() == null
                || !lieferantId.equals(quelle.getLieferant().getId())) {
            return ResponseEntity.notFound().build();
        }
        var ziele = lieferantDokumentRepository.findAllById(verknuepfteIds);
        if (ziele.size() != verknuepfteIds.size() || ziele.stream().anyMatch(z -> !typen.contains(z.getTyp()))) {
            return ResponseEntity.notFound().build();
        }
        try {
            return dokumentZugriffService.beschraenkeDokument(
                    dokumentService.addVerknuepfungen(dokumentId, verknuepfteIds), typen)
                    .map(ResponseEntity::ok)
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /** Rechte des Mitarbeiters (Handy-Token) für Lieferanten-Dokumente. */
    @GetMapping("/berechtigungen")
    public ResponseEntity<LieferantDokumentDto.BerechtigungenResponse> getBerechtigungen(
            @RequestParam("token") String token) {
        // Nur aktive Mitarbeiter: deaktivierte verlieren mit altem Token sofort den Zugriff.
        var mitarbeiter = anmeldeCodes.findeAktiven(token).orElse(null);
        if (mitarbeiter == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(dokumentService.getBerechtigungen(mitarbeiter.getId()));
    }

    /**
     * Download eines Lieferanten-Dokuments. Nicht sichtbare Dokumente antworten 404, damit
     * ihre Existenz nicht verraten wird.
     */
    @GetMapping("/{lieferantId}/dokumente/{dokumentId}/download")
    public ResponseEntity<byte[]> downloadDokument(
            @PathVariable Long lieferantId,
            @PathVariable Long dokumentId,
            @RequestParam(value = "token", required = false) String token,
            Authentication authentication) {
        var sichtbareTypen = dokumentZugriffService.sichtbareTypen(token, authentication);
        if (sichtbareTypen.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        var dokument = dokumentZugriffService.sichtbaresDokument(lieferantId, dokumentId, sichtbareTypen.get())
                .orElse(null);
        if (dokument == null) {
            return ResponseEntity.notFound().build();
        }
        Path filePath = dokumentDateiService.findeDatei(dokument).orElse(null);
        if (filePath == null) {
            return ResponseEntity.notFound().build();
        }
        try {
            byte[] bytes = Files.readAllBytes(filePath);
            String filename = dokument.getEffektiverDateiname();
            String inlineTyp = LieferantDateiAntwort.sichererInlineTyp(filePath);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, LieferantDateiAntwort.disposition(inlineTyp,
                            filename != null ? filename : filePath.getFileName().toString()))
                    .header(HttpHeaders.CONTENT_TYPE, LieferantDateiAntwort.inhaltsTyp(inlineTyp))
                    .header("X-Content-Type-Options", "nosniff")
                    .body(bytes);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}
