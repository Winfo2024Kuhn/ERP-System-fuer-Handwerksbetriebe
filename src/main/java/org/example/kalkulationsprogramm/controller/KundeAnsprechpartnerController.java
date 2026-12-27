package org.example.kalkulationsprogramm.controller;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.Kunde.KundeAnsprechpartnerDto;
import org.example.kalkulationsprogramm.dto.ansprechpartner.AnsprechpartnerFelderDto;
import org.example.kalkulationsprogramm.service.ansprechpartner.KundeAnsprechpartnerService;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Ansprechpartner eines Kunden (Reiter „Ansprechpartner“). Wie alle
 * {@code /api/kunden/**}-Endpunkte für angemeldete Büro-Nutzer (Session + CSRF);
 * die Handy-App darf sie nicht aufrufen (nicht in {@code MobileApiPolicy}).
 */
@RestController
@RequestMapping("/api/kunden/{kundeId}/ansprechpartner")
@Validated
@RequiredArgsConstructor
public class KundeAnsprechpartnerController {

    private static final String UNGUELTIGE_ID = "Ungültige ID.";

    private final KundeAnsprechpartnerService service;

    @GetMapping
    public List<KundeAnsprechpartnerDto> liste(@PathVariable @Positive(message = UNGUELTIGE_ID) Long kundeId) {
        return service.liste(kundeId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public KundeAnsprechpartnerDto anlegen(@PathVariable @Positive(message = UNGUELTIGE_ID) Long kundeId,
                                               @RequestBody AnsprechpartnerFelderDto eingabe) {
        return service.anlegen(kundeId, eingabe);
    }

    @PutMapping("/{ansprechpartnerId}")
    public KundeAnsprechpartnerDto aendern(@PathVariable @Positive(message = UNGUELTIGE_ID) Long kundeId,
                                               @PathVariable @Positive(message = UNGUELTIGE_ID) Long ansprechpartnerId,
                                               @RequestBody AnsprechpartnerFelderDto eingabe) {
        return service.aendern(kundeId, ansprechpartnerId, eingabe);
    }

    /** Macht die Person zum Hauptansprechpartner; Antwort ist die ganze Liste wie bei {@link #liste}. */
    @PutMapping("/{ansprechpartnerId}/haupt")
    public List<KundeAnsprechpartnerDto> macheZumHaupt(
            @PathVariable @Positive(message = UNGUELTIGE_ID) Long kundeId,
            @PathVariable @Positive(message = UNGUELTIGE_ID) Long ansprechpartnerId) {
        return service.macheZumHaupt(kundeId, ansprechpartnerId);
    }

    @DeleteMapping("/{ansprechpartnerId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void loeschen(@PathVariable @Positive(message = UNGUELTIGE_ID) Long kundeId,
                         @PathVariable @Positive(message = UNGUELTIGE_ID) Long ansprechpartnerId) {
        service.loeschen(kundeId, ansprechpartnerId);
    }
}
