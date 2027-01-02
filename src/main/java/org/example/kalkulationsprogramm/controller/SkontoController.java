package org.example.kalkulationsprogramm.controller;

import java.util.Map;

import org.example.kalkulationsprogramm.config.NurAdminAmPc;
import org.example.kalkulationsprogramm.dto.Skonto.KundenSkontoDto;
import org.example.kalkulationsprogramm.dto.Skonto.SkontoEinstellungDto;
import org.example.kalkulationsprogramm.repository.KundeRepository;
import org.example.kalkulationsprogramm.service.skonto.SkontoEinstellungService;
import org.example.kalkulationsprogramm.service.skonto.SkontoVorgaben;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

/** Skonto auf Kundenrechnungen: Vorgabe der Firma und was für einen Kunden gilt (Issue #472). */
@RestController
@Validated
@RequiredArgsConstructor
public class SkontoController {

    private final SkontoEinstellungService einstellungen;
    private final SkontoVorgaben vorgaben;
    private final KundeRepository kunden;

    @GetMapping("/api/firma/skonto")
    public SkontoEinstellungDto einstellung() {
        return einstellungen.lese();
    }

    /** Wirkt nur auf neue Dokumente ohne Vorgänger. Nur Admins (auch in der SecurityConfig geregelt). */
    @NurAdminAmPc("Das Skonto in den Einstellungen kann nur ein Admin ändern.")
    @PutMapping("/api/firma/skonto")
    public SkontoEinstellungDto speichere(@RequestBody SkontoEinstellungDto eingabe) {
        return einstellungen.speichere(eingabe);
    }

    @GetMapping("/api/kunden/{id}/skonto")
    public KundenSkontoDto fuerKunden(@PathVariable @Positive(message = "Diesen Kunden gibt es nicht.") Long id) {
        return kunden.findById(id).map(vorgaben::fuer).map(KundenSkontoDto::aus)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Kunde wurde nicht gefunden."));
    }

    /** Prozent oder Tage unlesbar; der gesendete Inhalt kommt nicht zurück. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unlesbar(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("message", "Prozent oder Tage stimmen nicht. Prüf die Angaben."));
    }
}
