package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.dto.Nummern.NummernProtokollSeiteDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernRegelDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernRegelnDto;
import org.example.kalkulationsprogramm.dto.Nummern.NummernVorschauDto;
import org.example.kalkulationsprogramm.service.nummern.NummernEinstellungen;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Einstellungen → Nummern für Belege: Muster der Auftrags-, Dokument- und Anfragenummern. Nur für Admins
 * ({@code /api/settings/**} in der SecurityConfig). Das Protokoll ist nur lesbar.
 */
@RestController
@RequestMapping("/api/settings/nummern")
@RequiredArgsConstructor
public class NummernEinstellungenController {

    private final NummernEinstellungen einstellungen;

    @GetMapping
    public NummernRegelnDto lade() {
        return einstellungen.lade();
    }

    @PutMapping("/{bereich}")
    public NummernRegelDto speichere(@PathVariable String bereich, @RequestBody NummernRegelDto regel,
            Authentication authentication) {
        return einstellungen.speichere(bereich, regel, FrontendUserPrincipal.anzeigenameAus(authentication));
    }

    @PostMapping("/{bereich}/vorschau")
    public NummernVorschauDto vorschau(@PathVariable String bereich, @RequestBody NummernRegelDto entwurf) {
        return einstellungen.vorschau(bereich, entwurf);
    }

    @GetMapping("/protokoll")
    public NummernProtokollSeiteDto protokoll(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return einstellungen.protokoll(page, size);
    }
}
