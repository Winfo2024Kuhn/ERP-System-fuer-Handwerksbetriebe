package org.example.kalkulationsprogramm.controller;

import org.example.kalkulationsprogramm.dto.Lieferant.BankverbindungAktivDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBankverbindungDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBankverbindungListeDto;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBankverbindungRequestDto;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.LieferantBankverbindungService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/**
 * Bankverbindungen eines Lieferanten (Reiter „Bankverbindungen“, Issue #546). Wie alle
 * {@code /api/lieferanten/**}-Endpunkte für angemeldete Büro-Nutzer (Session + CSRF), nicht für die
 * Handy-App. Bestätigen nur mit dem Recht „Rechnungen genehmigen“ (sonst 403). Kein Löschen.
 */
@RestController
@RequestMapping("/api/lieferanten/{lieferantId}/bankverbindungen")
@Validated
@RequiredArgsConstructor
public class LieferantBankverbindungController {

    private static final String UNGUELTIGE_ID = "Ungültige ID.";

    private final LieferantBankverbindungService service;

    @GetMapping
    public LieferantBankverbindungListeDto liste(@PathVariable @Positive(message = UNGUELTIGE_ID) Long lieferantId,
            Authentication authentication) {
        return service.liste(lieferantId, authentication);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LieferantBankverbindungDto anlegen(@PathVariable @Positive(message = UNGUELTIGE_ID) Long lieferantId,
            @RequestBody(required = false) LieferantBankverbindungRequestDto eingabe, Authentication authentication) {
        return service.anlegen(lieferantId, eingabe, authentication);
    }

    @PutMapping("/{id}")
    public LieferantBankverbindungDto aendern(@PathVariable @Positive(message = UNGUELTIGE_ID) Long lieferantId,
            @PathVariable @Positive(message = UNGUELTIGE_ID) Long id,
            @RequestBody(required = false) LieferantBankverbindungRequestDto eingabe, Authentication authentication) {
        return service.aendern(lieferantId, id, eingabe, authentication);
    }

    @PostMapping("/{id}/bestaetigen")
    public LieferantBankverbindungDto bestaetigen(@PathVariable @Positive(message = UNGUELTIGE_ID) Long lieferantId,
            @PathVariable @Positive(message = UNGUELTIGE_ID) Long id, Authentication authentication) {
        return service.bestaetigen(lieferantId, id, authentication);
    }

    @PatchMapping("/{id}/aktiv")
    public LieferantBankverbindungDto aktiv(@PathVariable @Positive(message = UNGUELTIGE_ID) Long lieferantId,
            @PathVariable @Positive(message = UNGUELTIGE_ID) Long id,
            @RequestBody(required = false) BankverbindungAktivDto eingabe, Authentication authentication) {
        return service.setzeAktiv(lieferantId, id, eingabe == null ? null : eingabe.aktiv(), authentication);
    }
}
