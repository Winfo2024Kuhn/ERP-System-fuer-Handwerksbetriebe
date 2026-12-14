package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.dto.kalender.AnfrageFristVorschauDto;
import org.example.kalkulationsprogramm.dto.kalender.KalenderEinstellungenDto;
import org.example.kalkulationsprogramm.service.terminkalender.KalenderEinstellungService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Einstellungen → Kalender: Antwortfrist für Website-Anfragen und „Wer sieht was“. Nur Admins – das prüft die
 * {@code SecurityConfig} für {@code /api/kalender/einstellungen} und {@code /api/kalender/anfrage-frist/**}.
 */
@RestController
@RequestMapping("/api/kalender")
@RequiredArgsConstructor
public class KalenderEinstellungController {

    private final KalenderEinstellungService service;

    @GetMapping("/einstellungen")
    public KalenderEinstellungenDto lese() {
        return service.lese();
    }

    @PutMapping("/einstellungen")
    public KalenderEinstellungenDto speichere(@RequestBody KalenderEinstellungenDto eingabe) {
        return service.speichere(eingabe);
    }

    /** Datum des Rückmelde-Termins für eine heute eingehende Anfrage; {@code bisWerktage} 1–30, sonst gespeichert. */
    @GetMapping("/anfrage-frist/vorschau")
    public AnfrageFristVorschauDto vorschau(@RequestParam(required = false) Integer bisWerktage) {
        return service.vorschau(bisWerktage);
    }
}
