package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantEmailDto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektEmailDto;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.LieferantEmailVersandService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;

/**
 * Mail an einen Lieferanten senden (multipart, mit Anhängen). Dieselbe Adresse mit JSON
 * ({@code POST /{id}/emails}, E-Mail-Adresse hinzufügen) bedient {@link LieferantenController};
 * Spring unterscheidet beide über {@code consumes}.
 */
@RestController
@RequestMapping("/api/lieferanten")
@RequiredArgsConstructor
public class LieferantEmailVersandController {

    private final LieferantenRepository lieferantenRepository;
    private final LieferantEmailVersandService versandService;

    @PostMapping(value = "/{id}/emails", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LieferantEmailDto> sendEmail(@PathVariable Long id,
            @RequestPart("dto") ProjektEmailDto dto,
            @RequestPart(value = "attachments", required = false) MultipartFile[] attachments) {
        Lieferanten lieferant = lieferantenRepository.findById(id).orElse(null);
        if (lieferant == null) {
            return ResponseEntity.notFound().build();
        }
        return versandService.sende(lieferant, dto, attachments)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.internalServerError().build());
    }
}
