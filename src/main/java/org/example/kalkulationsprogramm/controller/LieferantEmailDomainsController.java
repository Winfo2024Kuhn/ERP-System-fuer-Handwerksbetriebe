package org.example.kalkulationsprogramm.controller;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.service.lieferantansprechpartner.LieferantEmailDomains;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Firmen-Domains eines Lieferanten für die Endungs-Auswahl beim Ansprechpartner. Wie die übrigen
 * {@code /api/lieferanten/**}-Endpunkte für angemeldete Büro-Nutzer (Session), nicht für die Handy-App.
 */
@RestController
@RequestMapping("/api/lieferanten/{lieferantId}/email-domains")
@Validated
@RequiredArgsConstructor
public class LieferantEmailDomainsController {

    private final LieferantEmailDomains domains;

    /** Antwort {@code { "domains": [...] }}. */
    public record DomainsDto(List<String> domains) {
    }

    @GetMapping
    public DomainsDto domains(@PathVariable @Positive(message = "Ungültige ID.") Long lieferantId) {
        return new DomainsDto(domains.fuer(lieferantId));
    }
}
