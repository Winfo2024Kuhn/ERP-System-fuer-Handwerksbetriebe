package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.dto.Email.SpamAuswertungDto;
import org.example.kalkulationsprogramm.service.einordnung.SpamAuswertungService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Spam-Auswertung für Admins ({@code SecurityConfig}): Wie oft wurde von Hand korrigiert, wie viel
 * hat die Prüfung selbst aussortiert, wie oft wurde die KI gefragt? Nur Zahlen, nur lesen.
 */
@RestController
@RequestMapping("/api/emails/spam-auswertung")
@RequiredArgsConstructor
public class SpamAuswertungController {

    private final SpamAuswertungService service;

    @GetMapping
    public SpamAuswertungDto auswerten(@RequestParam(value = "tage", defaultValue = "30") int tage) {
        try {
            return service.auswerten(tage);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }
}
