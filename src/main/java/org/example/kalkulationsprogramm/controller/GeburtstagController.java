package org.example.kalkulationsprogramm.controller;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.config.HandyAnmeldung;
import org.example.kalkulationsprogramm.dto.kalender.GeburtstagDto;
import org.example.kalkulationsprogramm.service.sichtregel.SichtBetrachterErmittlung;
import org.example.kalkulationsprogramm.service.terminkalender.geburtstag.GeburtstagsKalender;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Geburtstage im Kalender – PC (jeder Angemeldete) und Handy (Code im Header {@code X-Auth-Token}, nie in der
 * Adresse). Höchstens 100 Tage je Abfrage; wer was sieht, regeln die Sichtregeln „Wer sieht was“.
 */
@RestController
@RequestMapping("/api/kalender")
@RequiredArgsConstructor
public class GeburtstagController {

    private final GeburtstagsKalender kalender;
    private final SichtBetrachterErmittlung ermittlung;

    @GetMapping("/geburtstage")
    public List<GeburtstagDto> geburtstage(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bis,
            Authentication authentication) {
        return kalender.geburtstage(von, bis, ermittlung.aus(authentication));
    }

    @GetMapping("/mobile/geburtstage")
    public List<GeburtstagDto> geburtstageHandy(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate von,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bis,
            Authentication authentication) {
        HandyAnmeldung.mitarbeiterId(); // 403 ohne Handy-Anmeldung
        return kalender.geburtstage(von, bis, ermittlung.aus(authentication));
    }
}
