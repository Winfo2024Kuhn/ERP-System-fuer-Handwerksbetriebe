package org.example.kalkulationsprogramm.controller;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.GemeinkostenEigenRequest;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.StundensatzEinstellungenRequest;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.UebernahmeErgebnisDto;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnUebernehmenRequest;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.ZusatzkostenRequest;
import org.example.kalkulationsprogramm.service.VerrechnungslohnService;
import org.example.kalkulationsprogramm.service.verrechnungslohn.StundensatzEinstellungenService;
import org.example.kalkulationsprogramm.service.verrechnungslohn.StundensatzZusatzkostenService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stundensatz-Rechner („Was muss meine Stunde kosten?“, Seite {@code /stundensatz-rechner}).
 * Nur für Admins ({@code SecurityConfig}: {@code /api/verrechnungslohn/**}) – die Rechnung zeigt
 * Lohnkosten je Mitarbeiter. Jede Änderung antwortet mit dem neu gerechneten Ergebnis.
 * Vertrag: {@code docs/stundensatz-rechner-api.md}.
 */
@RestController
@RequestMapping("/api/verrechnungslohn")
@RequiredArgsConstructor
@Validated
public class VerrechnungslohnController {

    private final VerrechnungslohnService verrechnungslohnService;
    private final StundensatzEinstellungenService einstellungenService;
    private final StundensatzZusatzkostenService zusatzkostenService;

    @GetMapping
    public VerrechnungslohnErgebnisDto berechne(@RequestParam @Min(2000) @Max(2100) int jahr) {
        return verrechnungslohnService.berechne(jahr);
    }

    @PutMapping("/{jahr}/einstellungen")
    public VerrechnungslohnErgebnisDto einstellungen(@PathVariable @Min(2000) @Max(2100) int jahr,
                                                     @RequestBody StundensatzEinstellungenRequest req) {
        einstellungenService.speichere(jahr, req);
        return verrechnungslohnService.berechne(jahr);
    }

    @PutMapping("/{jahr}/gemeinkosten/{schluessel}")
    public VerrechnungslohnErgebnisDto eigenerBetrag(@PathVariable @Min(2000) @Max(2100) int jahr,
                                                     @PathVariable String schluessel,
                                                     @RequestBody GemeinkostenEigenRequest req) {
        einstellungenService.setzeEigenenBetrag(jahr, schluessel, req == null ? null : req.betragJahr());
        return verrechnungslohnService.berechne(jahr);
    }

    @PostMapping("/{jahr}/zusatzkosten")
    public VerrechnungslohnErgebnisDto zusatzkostenAnlegen(@PathVariable @Min(2000) @Max(2100) int jahr,
                                                           @RequestBody ZusatzkostenRequest req) {
        zusatzkostenService.anlegen(jahr, req);
        return verrechnungslohnService.berechne(jahr);
    }

    @PutMapping("/{jahr}/zusatzkosten/{id}")
    public VerrechnungslohnErgebnisDto zusatzkostenAendern(@PathVariable @Min(2000) @Max(2100) int jahr,
                                                           @PathVariable @Positive long id,
                                                           @RequestBody ZusatzkostenRequest req) {
        zusatzkostenService.aendern(jahr, id, req);
        return verrechnungslohnService.berechne(jahr);
    }

    @DeleteMapping("/{jahr}/zusatzkosten/{id}")
    public VerrechnungslohnErgebnisDto zusatzkostenLoeschen(@PathVariable @Min(2000) @Max(2100) int jahr,
                                                            @PathVariable @Positive long id) {
        zusatzkostenService.loeschen(jahr, id);
        return verrechnungslohnService.berechne(jahr);
    }

    /** Schreibt den mit den gespeicherten Einstellungen gerechneten Satz auf alle Arbeitsgänge. */
    @PostMapping("/uebernehmen")
    public UebernahmeErgebnisDto uebernehmen(@RequestBody VerrechnungslohnUebernehmenRequest req) {
        return verrechnungslohnService.uebernehmen(req == null ? null : req.jahr(), req != null && req.nurErhoehungen());
    }
}
