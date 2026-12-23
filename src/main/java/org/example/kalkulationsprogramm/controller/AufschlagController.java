package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.service.AufschlagBerechtigungService;
import org.example.kalkulationsprogramm.service.AufschlagService;
import org.example.kalkulationsprogramm.service.AufschlagService.Aenderungen;
import org.example.kalkulationsprogramm.service.AufschlagService.Uebersicht;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/**
 * Aufschläge einstellen: allgemein und je Kategorie, alle Änderungen in einem Speichern. Der Aufschlag am Artikel bleibt am Artikel. Ansehen und Ändern darf nur, wer das Recht
 * „Aufschläge ändern“ hat (Administratoren immer); {@code /berechtigung} darf jeder angemeldete Benutzer fragen, damit die Oberfläche den Knopf zeigt oder nicht.
 */
@RestController
@RequestMapping("/api/aufschlaege")
@RequiredArgsConstructor
public class AufschlagController {

    private final AufschlagService service;
    private final AufschlagBerechtigungService berechtigung;

    /** Darf der angemeldete Benutzer die Aufschläge ändern? */
    public record Berechtigung(boolean darfAendern) { }

    @GetMapping("/berechtigung")
    public Berechtigung berechtigung(Authentication authentication) {
        return new Berechtigung(berechtigung.darfAendern(authentication));
    }

    @GetMapping
    public Uebersicht uebersicht(Authentication authentication) {
        berechtigung.verlange(authentication);
        return service.uebersicht();
    }

    /** Speichert alle mitgeschickten Aufschläge zusammen oder, bei einem Fehler, keinen davon. */
    @PutMapping
    public Uebersicht speichere(@RequestBody Aenderungen aenderungen, Authentication authentication) {
        berechtigung.verlange(authentication);
        return service.speichere(aenderungen);
    }
}
