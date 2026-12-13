package org.example.kalkulationsprogramm.controller;

import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantNotizDto;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.LieferantNotizService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/** Notizen zu einem Lieferanten (Reiter „Notizen“). Fachlogik in {@link LieferantNotizService}. */
@RestController
@RequestMapping("/api/lieferanten")
@RequiredArgsConstructor
public class LieferantNotizController {

    private final LieferantenRepository lieferantenRepository;
    private final LieferantNotizService notizService;

    @GetMapping("/{id}/notizen")
    public ResponseEntity<List<LieferantNotizDto>> listNotizen(
            @PathVariable Long id,
            @RequestParam(value = "q", required = false) String query) {
        if (!lieferantenRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(notizService.liste(id, query));
    }

    @PostMapping("/{id}/notizen")
    @Transactional
    public ResponseEntity<LieferantNotizDto> createNotiz(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        Lieferanten lieferant = lieferantenRepository.findById(id).orElse(null);
        if (lieferant == null) {
            return ResponseEntity.notFound().build();
        }
        String text = body.get("text");
        if (!StringUtils.hasText(text)) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(notizService.anlegen(lieferant, text));
    }

    @DeleteMapping("/{id}/notizen/{notizId}")
    @Transactional
    public ResponseEntity<Void> deleteNotiz(
            @PathVariable Long id,
            @PathVariable Long notizId) {
        if (!lieferantenRepository.existsById(id) || !notizService.loesche(id, notizId)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.noContent().build();
    }
}
