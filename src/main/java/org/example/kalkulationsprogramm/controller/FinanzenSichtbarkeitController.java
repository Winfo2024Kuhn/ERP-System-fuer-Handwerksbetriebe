package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.service.finanzen.FinanzenSichtbarkeitService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Darf der angemeldete PC-Benutzer den Reiter „Finanzen & Controlling“ sehen? Jeder Angemeldete
 * darf fragen (Antwort ja/nein, nie 403); die Oberfläche blendet danach Menü und Seiten ein oder aus.
 */
@RestController
@RequiredArgsConstructor
public class FinanzenSichtbarkeitController {

    public record Sichtbarkeit(boolean darfFinanzenSehen) {
    }

    private final FinanzenSichtbarkeitService sichtbarkeitService;

    @GetMapping("/api/finanzen/sichtbarkeit")
    public Sichtbarkeit sichtbarkeit(Authentication authentication) {
        return new Sichtbarkeit(sichtbarkeitService.darfFinanzenSehen(authentication));
    }
}
