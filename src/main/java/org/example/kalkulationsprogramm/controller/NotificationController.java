package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungErledigtRequest;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungKategorienErledigtRequest;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungKategorienErledigtDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungZusammenfassungDto;
import org.example.kalkulationsprogramm.service.benachrichtigung.BenachrichtigungService;
import org.example.kalkulationsprogramm.service.benachrichtigung.BenachrichtigungZuruecknahme;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Benachrichtigungs-Glocke: Inhalt laden und Einträge erledigen. Was erledigt ist, merkt sich der
 * Server pro Benutzer – so bleibt es auch nach Neuladen, im neuen Tab und am anderen PC weg.
 */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final BenachrichtigungService benachrichtigungService;
    private final BenachrichtigungZuruecknahme zuruecknahme;

    /**
     * @param alle {@code true} für die Seite „Benachrichtigungen“ (viele Einträge je Kategorie),
     *             sonst die Kurzfassung für die Glocke
     */
    @GetMapping("/summary")
    public BenachrichtigungZusammenfassungDto getSummary(@RequestParam(required = false) Long mitarbeiterId,
            @RequestParam(defaultValue = "false") boolean alle, Authentication authentication) {
        return benachrichtigungService.zusammenfassung(mitarbeiterId, authentication, alle);
    }

    /** Einzelne Einträge erledigen; Mails werden dabei als gelesen markiert. */
    @PostMapping("/erledigt")
    public ResponseEntity<Void> erledigen(@Valid @RequestBody BenachrichtigungErledigtRequest request,
            Authentication authentication) {
        try {
            benachrichtigungService.erledigen(request.ids(), authentication);
        } catch (BenachrichtigungService.NichtAngemeldetException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, e.getMessage());
        }
        return ResponseEntity.noContent().build();
    }

    /** Rückgängig: Einträge erscheinen für den angemeldeten Benutzer wieder; Mails sind für ihn wieder ungelesen. */
    @PostMapping("/erledigt/zuruecknehmen")
    public ResponseEntity<Void> zuruecknehmen(@Valid @RequestBody BenachrichtigungErledigtRequest request,
            Authentication authentication) {
        try {
            zuruecknahme.zuruecknehmen(request.ids(), authentication);
        } catch (BenachrichtigungService.NichtAngemeldetException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, e.getMessage());
        }
        return ResponseEntity.noContent().build();
    }

    /** Alle Neuigkeiten der Kategorien abhaken, nicht nur die angezeigten. Aufgaben bleiben stehen. */
    @PostMapping("/erledigt/kategorien")
    public BenachrichtigungKategorienErledigtDto kategorienErledigen(
            @Valid @RequestBody BenachrichtigungKategorienErledigtRequest request, Authentication authentication) {
        if (!BenachrichtigungService.KATEGORIEN.containsAll(request.kategorien())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Diese Kategorie gibt es nicht.");
        }
        try {
            return benachrichtigungService.kategorienErledigen(request.kategorien(), request.mitarbeiterId(),
                    authentication);
        } catch (BenachrichtigungService.NichtAngemeldetException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, e.getMessage());
        }
    }
}
