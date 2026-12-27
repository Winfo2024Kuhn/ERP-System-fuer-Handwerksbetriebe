package org.example.kalkulationsprogramm.controller;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.config.AuchOhneAdminAmPc;
import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.MonatsabschlussDto;
import org.example.kalkulationsprogramm.service.MonatsabschlussService;
import org.example.kalkulationsprogramm.service.MonatsabschlussBerechtigungService;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * Einen Monat abschließen und wieder öffnen, nur für Admins. Der Zeitkalender liest auch ohne
 * Admin-Rolle das Recht und den Stand eines Monats, dann ohne Verlauf.
 */
@RestController
@NurAdminAmPc(MonatsabschlussBerechtigungService.NUR_ADMIN)
@RequestMapping("/api/zeitverwaltung/monatsabschluesse")
@RequiredArgsConstructor
public class MonatsabschlussController {
    private final MonatsabschlussService abschlussService;
    private final MonatsabschlussBerechtigungService berechtigungService;

    @AuchOhneAdminAmPc("Zeitkalender: blendet die Knöpfe zum Abschließen aus")
    @GetMapping("/berechtigung")
    public MonatsabschlussDto.Berechtigung berechtigung(Authentication authentication) {
        return new MonatsabschlussDto.Berechtigung(berechtigungService.darfMonatAbschliessen(authentication));
    }

    @AuchOhneAdminAmPc("Zeitkalender: zeigt, ob der Monat offen oder abgeschlossen ist")
    @GetMapping("/{mitarbeiterId}/{jahr}/{monat}")
    public MonatsabschlussDto status(@PathVariable Long mitarbeiterId, @PathVariable int jahr, @PathVariable int monat,
            Authentication authentication) {
        return abschlussService.status(mitarbeiterId, jahr, monat, PostfachSichtbarkeitService.istAdmin(authentication));
    }

    @PostMapping("/{mitarbeiterId}/{jahr}/{monat}/abschliessen")
    public MonatsabschlussDto abschliessen(@PathVariable Long mitarbeiterId, @PathVariable int jahr,
            @PathVariable int monat, Authentication authentication) {
        return abschlussService.abschliessen(mitarbeiterId, jahr, monat, authentication);
    }

    @PostMapping("/{mitarbeiterId}/{jahr}/{monat}/oeffnen")
    public MonatsabschlussDto oeffnen(@PathVariable Long mitarbeiterId, @PathVariable int jahr,
            @PathVariable int monat, Authentication authentication) {
        return abschlussService.oeffnen(mitarbeiterId, jahr, monat, authentication);
    }
}
