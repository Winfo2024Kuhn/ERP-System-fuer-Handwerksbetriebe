package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangEinstellung;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Schalter „Wareneingang am Handy kontrollieren“ für den ganzen Betrieb. Lesen darf jeder angemeldete Benutzer am PC,
 * ändern nur ein Admin ({@code SecurityConfig}).
 */
@RestController
@RequestMapping("/api/einstellungen/wareneingang")
@RequiredArgsConstructor
public class WareneingangEinstellungController {

    private final WareneingangEinstellung einstellung;

    @GetMapping
    public Einstellung lesen() {
        return new Einstellung(einstellung.istErweitert());
    }

    @PutMapping
    public Einstellung speichern(@RequestBody Einstellung eingabe) {
        return new Einstellung(einstellung.speichere(eingabe.erweitert()));
    }

    /** erweitert: {@code true} = Mitarbeiter kontrollieren jede Position, {@code false} = Scannen genügt. */
    public record Einstellung(Boolean erweitert) {
    }
}
