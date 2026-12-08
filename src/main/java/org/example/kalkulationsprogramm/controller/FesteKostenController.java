package org.example.kalkulationsprogramm.controller;

import jakarta.validation.constraints.Positive;

import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenDto;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenEingabe;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenSummeDto;
import org.example.kalkulationsprogramm.dto.festekosten.FesteKostenVorschlaegeDto;
import org.example.kalkulationsprogramm.service.festekosten.FesteKostenService;
import org.example.kalkulationsprogramm.service.festekosten.FesteKostenVorschlaege;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Feste Kosten (Kosten ohne Eingangsrechnung) für die Erfolgsanalyse. Nur mit dem Recht
 * „Finanzen & Controlling“ – das prüft der {@code FinanzenZugriffInterceptor} für {@code /api/feste-kosten/**}.
 */
@Validated
@RestController
@RequestMapping("/api/feste-kosten")
public class FesteKostenController {

    private final FesteKostenService service;
    private final FesteKostenVorschlaege vorschlaege;

    public FesteKostenController(FesteKostenService service, FesteKostenVorschlaege vorschlaege) {
        this.service = service;
        this.vorschlaege = vorschlaege;
    }

    /** Seite der festen Kosten: Standard 50, höchstens 100 je Seite. */
    @GetMapping
    public Seite<FesteKostenDto> seite(@RequestParam(defaultValue = "0") int seite,
            @RequestParam(defaultValue = "50") int groesse) {
        return service.seite(seite, groesse);
    }

    @GetMapping("/summe")
    public FesteKostenSummeDto summe() {
        return service.summe();
    }

    @GetMapping("/vorschlaege")
    public FesteKostenVorschlaegeDto vorschlaege() {
        return vorschlaege.vorschlaege();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FesteKostenDto anlegen(@RequestBody FesteKostenEingabe eingabe) {
        return service.anlegen(eingabe);
    }

    @PutMapping("/{id}")
    public FesteKostenDto aendern(@PathVariable @Positive Long id, @RequestBody FesteKostenEingabe eingabe) {
        return service.aendern(id, eingabe);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void loeschen(@PathVariable @Positive Long id) {
        service.loeschen(id);
    }
}
