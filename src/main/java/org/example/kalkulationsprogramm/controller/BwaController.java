package org.example.kalkulationsprogramm.controller;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.BwaAendernRequest;
import org.example.kalkulationsprogramm.dto.BwaHandRequest;
import org.example.kalkulationsprogramm.dto.BwaPositionDto;
import org.example.kalkulationsprogramm.dto.BwaPositionRequest;
import org.example.kalkulationsprogramm.dto.BwaUploadDto;
import org.example.kalkulationsprogramm.service.bwa.BwaHochladenService;
import org.example.kalkulationsprogramm.service.bwa.BwaPositionService;
import org.example.kalkulationsprogramm.service.bwa.BwaService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * BWAs vom Steuerberater: ansehen, hochladen, von Hand anlegen, neu lesen und Kostenzeilen
 * pflegen. Nur für Admins ({@code SecurityConfig}: {@code /api/bwa/**}). Vertrag und Fachregeln:
 * {@code docs/stundensatz-rechner-api.md}.
 */
@RestController
@RequestMapping("/api/bwa")
@RequiredArgsConstructor
@Validated
public class BwaController {

    private final BwaService bwaService;
    private final BwaHochladenService hochladenService;
    private final BwaPositionService positionService;

    @GetMapping("/jahre")
    public List<Integer> jahre() {
        return bwaService.jahre();
    }

    @GetMapping("/jahr/{jahr}")
    public List<BwaUploadDto> fuerJahr(@PathVariable @Min(2000) @Max(2100) int jahr) {
        return bwaService.fuerJahr(jahr);
    }

    @GetMapping("/{id}")
    public BwaUploadDto mitZeilen(@PathVariable @Positive long id) {
        return bwaService.mitZeilen(id);
    }

    /** Die PDF im Browser ({@code inline}) oder mit {@code ?download=true} als Download. */
    @GetMapping("/{id}/pdf")
    public ResponseEntity<Resource> pdf(@PathVariable @Positive long id,
                                        @RequestParam(defaultValue = "false") boolean download) {
        return bwaService.pdf(id)
                .map(datei -> {
                    String name = datei.dateiname() == null || datei.dateiname().isBlank() ? "bwa.pdf" : datei.dateiname();
                    ContentDisposition art = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                            .filename(name, StandardCharsets.UTF_8).build();
                    return ResponseEntity.ok()
                            .contentType(MediaType.APPLICATION_PDF)
                            .header(HttpHeaders.CONTENT_DISPOSITION, art.toString())
                            .header("X-Content-Type-Options", "nosniff")
                            .<Resource>body(new FileSystemResource(datei.pfad()));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/hochladen")
    @ResponseStatus(HttpStatus.CREATED)
    public BwaUploadDto hochladen(@RequestParam(value = "datei", required = false) MultipartFile datei,
                                  @RequestParam(required = false) Integer jahr,
                                  @RequestParam(required = false) Integer monat) {
        return hochladenService.hochladen(datei, jahr, monat);
    }

    @PostMapping("/hand")
    @ResponseStatus(HttpStatus.CREATED)
    public BwaUploadDto vonHand(@RequestBody BwaHandRequest req) {
        return bwaService.legeVonHandAn(req);
    }

    @PutMapping("/{id}")
    public BwaUploadDto aendern(@PathVariable @Positive long id, @RequestBody BwaAendernRequest req) {
        return bwaService.aendere(id, req);
    }

    @PostMapping("/{id}/neu-lesen")
    public BwaUploadDto neuLesen(@PathVariable @Positive long id) {
        return hochladenService.neuLesen(id);
    }

    @PostMapping("/{id}/positionen")
    @ResponseStatus(HttpStatus.CREATED)
    public BwaPositionDto zeileAnlegen(@PathVariable @Positive long id, @RequestBody BwaPositionRequest req) {
        return positionService.anlegen(id, req);
    }

    @PutMapping("/{id}/positionen/{positionId}")
    public BwaPositionDto zeileAendern(@PathVariable @Positive long id, @PathVariable @Positive long positionId,
                                       @RequestBody BwaPositionRequest req) {
        return positionService.aendern(id, positionId, req);
    }

    @DeleteMapping("/{id}/positionen/{positionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void zeileLoeschen(@PathVariable @Positive long id, @PathVariable @Positive long positionId) {
        positionService.loeschen(id, positionId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void loeschen(@PathVariable @Positive long id) {
        bwaService.loesche(id);
    }
}
