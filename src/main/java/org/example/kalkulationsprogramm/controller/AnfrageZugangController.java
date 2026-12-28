package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageZugangDto;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageZugangEmailDto;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.anfragezugang.AnfrageZugangService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Zugang zu einer Anfrage freigeben, verlängern und entziehen ({@code docs/ANFRAGE_ZUGANG.md}).
 * Nur am PC: Die Pfade stehen bewusst nicht in {@code MobileApiPolicy}.
 */
@RestController
@RequestMapping("/api/anfragen/{id}/zugang")
@RequiredArgsConstructor
public class AnfrageZugangController {

    private final AnfrageZugangService zugangService;
    private final AngemeldeterMitarbeiterService angemeldeterMitarbeiter;

    @GetMapping
    public AnfrageZugangDto stand(@PathVariable Long id) {
        return zugangService.stand(id);
    }

    /** Freigeben und genauso verlängern. */
    @PostMapping
    public AnfrageZugangDto freigeben(@PathVariable Long id, @RequestBody AnfrageZugangEmailDto dto,
            Authentication authentication) {
        return zugangService.freigeben(id, dto.email(), angemeldeterMitarbeiter.bearbeiter(authentication));
    }

    @PostMapping("/entziehen")
    public AnfrageZugangDto entziehen(@PathVariable Long id, @RequestBody AnfrageZugangEmailDto dto,
            Authentication authentication) {
        return zugangService.entziehen(id, dto.email(), angemeldeterMitarbeiter.bearbeiter(authentication));
    }
}
